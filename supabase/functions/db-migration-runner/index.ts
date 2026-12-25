// Supabase Edge Function: db-migration-runner
// Secure admin/developer-only validation, dry-run inspection, destructive SQL guard,
// safe app_config application, and admin_audit_logs recording.
//
// Required Supabase Edge Function Secrets (never embed in the Android APK):
//   - SUPABASE_URL
//   - SUPABASE_ANON_KEY
//   - SUPABASE_SERVICE_ROLE_KEY

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const MAX_MIGRATION_BYTES = 2 * 1024 * 1024; // 2 MB
const ALLOWED_TYPES = new Set(["sql_schema", "json_data", "csv_data", "app_config"]);
const ALLOWED_APP_CONFIG_KEYS = new Set([
  "maintenance_mode",
  "maintenance_message",
  "announcement_text",
  "announcement_enabled",
  "stories_enabled",
  "calls_enabled",
  "registrations_enabled",
  "min_android_version",
]);

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface MigrationPayload {
  file_name?: string;
  file_type?: string;
  content?: string;
  size_bytes?: number;
  dry_run?: boolean;
}

interface DangerousFinding {
  rule: string;
  severity: "block" | "warn";
  detail: string;
}

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json; charset=utf-8" },
  });
}

function scanDangerousSql(sql: string): DangerousFinding[] {
  const findings: DangerousFinding[] = [];
  // Strip SQL line and block comments before pattern checks
  const cleaned = sql
    .replace(/--[^\n]*/g, " ")
    .replace(/\/\*[\s\S]*?\*\//g, " ");

  const rules: Array<{ rule: string; severity: "block" | "warn"; pattern: RegExp; detail: string }> = [
    {
      rule: "drop_table_or_schema",
      severity: "block",
      pattern: /\bDROP\s+(?:TABLE|SCHEMA|DATABASE|FUNCTION)\b/i,
      detail: "DROP TABLE/SCHEMA/DATABASE/FUNCTION is blocked for safety.",
    },
    {
      rule: "truncate",
      severity: "block",
      pattern: /\bTRUNCATE\s+(?:TABLE\s+)?/i,
      detail: "TRUNCATE removes all rows and is blocked.",
    },
    {
      rule: "disable_rls",
      severity: "block",
      pattern: /\bDISABLE\s+ROW\s+LEVEL\s+SECURITY\b/i,
      detail: "Disabling Row-Level Security (RLS) is strictly prohibited.",
    },
    {
      rule: "server_program_or_file",
      severity: "block",
      pattern: /\b(?:COPY\b[\s\S]{0,120}\bPROGRAM\b|pg_read_file|pg_write_file|pg_execute_server_program)\b/i,
      detail: "Filesystem or server program execution commands are prohibited.",
    },
    {
      rule: "alter_drop",
      severity: "warn",
      pattern: /\bALTER\s+TABLE\s+\S+\s+DROP\b/i,
      detail: "ALTER TABLE ... DROP can permanently remove columns or constraints.",
    },
    {
      rule: "delete_from",
      severity: "warn",
      pattern: /\bDELETE\s+FROM\b(?![\s\S]{0,200}\bWHERE\b)/i,
      detail: "DELETE FROM without an apparent WHERE clause detected.",
    },
    {
      rule: "grant_public",
      severity: "warn",
      pattern: /\bGRANT\s+ALL\b[\s\S]{0,80}\bTO\s+(?:PUBLIC|anon)\b/i,
      detail: "Granting ALL privileges to PUBLIC or anon weakens zero-trust security.",
    },
  ];

  for (const r of rules) {
    if (r.pattern.test(cleaned)) {
      findings.push({ rule: r.rule, severity: r.severity, detail: r.detail });
    }
  }
  return findings;
}

function detectAffectedItems(fileType: string, content: string): string[] {
  if (fileType === "sql_schema") {
    const matches = content.matchAll(
      /\bCREATE\s+(?:TABLE|INDEX|UNIQUE\s+INDEX|OR\s+REPLACE\s+FUNCTION|TRIGGER)\s+(?:IF\s+NOT\s+EXISTS\s+)?(?:public\.)?([a-zA-Z0-9_]+)/gi,
    );
    return Array.from(new Set(Array.from(matches, (m) => m[1]))).slice(0, 30);
  }
  if (fileType === "app_config" || fileType === "json_data") {
    try {
      const parsed = JSON.parse(content);
      if (Array.isArray(parsed)) return [`array_items:${parsed.length}`];
      if (parsed && typeof parsed === "object") return Object.keys(parsed).slice(0, 30);
    } catch {
      return [];
    }
  }
  if (fileType === "csv_data") {
    const header = content.split(/\r?\n/, 1)[0] ?? "";
    return header.split(",").map((s) => s.trim().replace(/^"|"$/g, "")).filter(Boolean).slice(0, 20);
  }
  return [];
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }
  if (req.method !== "POST") {
    return jsonResponse({ ok: false, executed: false, message: "Method not allowed." }, 405);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !anonKey || !serviceRoleKey) {
    return jsonResponse({ ok: false, executed: false, message: "Server Supabase env vars are missing." }, 500);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ ok: false, executed: false, message: "Missing bearer authorization token." }, 401);
  }

  // 1. Authenticate caller via their JWT
  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
  });
  const { data: authData, error: authError } = await userClient.auth.getUser();
  if (authError || !authData?.user) {
    return jsonResponse({ ok: false, executed: false, message: "Invalid or expired user session." }, 401);
  }

  const callerId = authData.user.id;
  const adminClient = createClient(supabaseUrl, serviceRoleKey);

  // 2. Verify developer/admin role in live `profiles` table (fail-closed)
  const { data: profile, error: profileError } = await adminClient
    .from("profiles")
    .select("id, role, is_developer, is_suspended")
    .eq("id", callerId)
    .maybeSingle();

  if (profileError || !profile) {
    return jsonResponse({ ok: false, executed: false, message: "Caller profile could not be verified." }, 403);
  }
  if (profile.is_suspended) {
    return jsonResponse({ ok: false, executed: false, message: "Suspended accounts cannot run migrations." }, 403);
  }
  const role = String(profile.role ?? "").toLowerCase();
  const isAuthorized = profile.is_developer === true || role === "developer" || role === "admin";
  if (!isAuthorized) {
    return jsonResponse({ ok: false, executed: false, message: "Developer or admin privileges required." }, 403);
  }

  // 3. Parse & validate payload
  let payload: MigrationPayload;
  try {
    payload = await req.json();
  } catch {
    return jsonResponse({ ok: false, executed: false, message: "Invalid JSON payload." }, 400);
  }

  const fileName = String(payload.file_name ?? "").trim().slice(0, 180) || "migration";
  const fileType = String(payload.file_type ?? "").trim().toLowerCase();
  const content = String(payload.content ?? "");
  const dryRun = payload.dry_run !== false; // default true for safety
  const byteSize = new TextEncoder().encode(content).length;

  if (!ALLOWED_TYPES.has(fileType)) {
    return jsonResponse({ ok: false, executed: false, dry_run: dryRun, message: "Unsupported file_type." }, 400);
  }
  if (byteSize === 0) {
    return jsonResponse({ ok: false, executed: false, dry_run: dryRun, message: "Migration content is empty." }, 400);
  }
  if (byteSize > MAX_MIGRATION_BYTES) {
    return jsonResponse({ ok: false, executed: false, dry_run: dryRun, message: "File exceeds 2 MB limit." }, 400);
  }

  const findings = fileType === "sql_schema" ? scanDangerousSql(content) : [];
  const blockedFindings = findings.filter((f) => f.severity === "block");
  const warnings = findings.map((f) => `[${f.severity.toUpperCase()}] ${f.detail}`);
  const affectedItems = detectAffectedItems(fileType, content);
  const runId = crypto.randomUUID();

  let executed = false;
  let message = "";

  // 4. Dry-run vs Apply
  if (dryRun) {
    message = blockedFindings.length > 0
      ? `Dry run complete: ${blockedFindings.length} blocking rule(s) triggered.`
      : `Dry run complete: ${affectedItems.length} item(s) detected, ready for review.`;
  } else if (blockedFindings.length > 0) {
    message = `Blocked: ${blockedFindings.map((b) => b.detail).join(" ")}`;
  } else if (fileType === "app_config") {
    let parsed: Record<string, unknown>;
    try {
      const raw = JSON.parse(content);
      if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
        return jsonResponse({ ok: false, executed: false, dry_run: false, message: "app_config JSON must be an object." }, 400);
      }
      parsed = raw as Record<string, unknown>;
    } catch {
      return jsonResponse({ ok: false, executed: false, dry_run: false, message: "Invalid JSON in app_config file." }, 400);
    }

    const sanitized: Record<string, unknown> = { id: 1, updated_at: new Date().toISOString() };
    const appliedKeys: string[] = [];
    for (const [k, v] of Object.entries(parsed)) {
      if (ALLOWED_APP_CONFIG_KEYS.has(k)) {
        sanitized[k] = v;
        appliedKeys.push(k);
      } else {
        warnings.push(`[WARN] Ignored non-allowlisted config key: ${k}`);
      }
    }
    if (appliedKeys.length === 0) {
      message = "No allowlisted app_config keys found to update.";
    } else {
      const { error: upsertErr } = await adminClient.from("app_config").upsert(sanitized, { onConflict: "id" });
      if (upsertErr) {
        message = `app_config update failed: ${upsertErr.message}`;
      } else {
        executed = true;
        message = `Applied ${appliedKeys.length} app_config key(s): ${appliedKeys.join(", ")}.`;
      }
    }
  } else if (fileType === "sql_schema") {
    // Only invoke a server-restricted RPC if the project explicitly provisioned it.
    const { error: rpcErr } = await adminClient.rpc("exec_migration_sql", { p_sql: content });
    if (rpcErr) {
      const missingRpc = rpcErr.message.toLowerCase().includes("does not exist") || rpcErr.code === "PGRST202";
      message = missingRpc
        ? "SQL validated with zero blocking rules. Run it inside Supabase SQL Editor (exec_migration_sql RPC is intentionally disabled)."
        : `SQL execution failed: ${rpcErr.message}`;
    } else {
      executed = true;
      message = `SQL schema migration executed (${affectedItems.length} object(s) detected).`;
    }
  } else {
    message = `${fileType.toUpperCase()} validated (${affectedItems.length} column/key item(s)). Stage verified; import rows via dedicated server pipeline.`;
  }

  // 5. Record every run in `admin_audit_logs`
  const { error: auditErr } = await adminClient.from("admin_audit_logs").insert({
    admin_id: callerId,
    action: dryRun ? "migration_dry_run" : (executed ? "migration_applied" : "migration_blocked_or_staged"),
    target_type: "database_migration",
    target_id: fileName,
    details: JSON.stringify({
      run_id: runId,
      file_type: fileType,
      size_bytes: byteSize,
      dry_run: dryRun,
      executed,
      blocked_count: blockedFindings.length,
      warnings_count: warnings.length,
      affected_items: affectedItems.slice(0, 15),
    }),
  });

  const auditLogged = !auditErr;
  if (auditErr) {
    warnings.push(`[WARN] Audit log insert failed: ${auditErr.message}`);
  }

  return jsonResponse({
    ok: blockedFindings.length === 0,
    id: runId,
    file_name: fileName,
    file_type: fileType,
    dry_run: dryRun,
    executed,
    blocked: blockedFindings.length > 0,
    audit_logged: auditLogged,
    affected_items: affectedItems,
    warnings,
    message,
  }, blockedFindings.length > 0 && !dryRun ? 422 : 200);
});
