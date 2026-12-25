package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun createChannelRequest_toJson_matchesChannelsSchema() {
    val req = com.example.data.repository.CreateChannelRequest(
      ownerId = "owner-123",
      name = "  Sumer News  ",
      username = "   ",
      description = "Official updates",
      avatarUrl = "",
      visibility = "public",
      isPrivate = true,
    )
    val json = req.toJson()
    val keys = mutableSetOf<String>()
    json.keys().forEach { keys.add(it) }
    org.junit.Assert.assertEquals(
      setOf("owner_id", "name", "username", "description", "avatar_url", "visibility", "is_private"),
      keys,
    )
    org.junit.Assert.assertEquals("owner-123", json.getString("owner_id"))
    org.junit.Assert.assertEquals("Sumer News", json.getString("name"))
    assertTrue(json.isNull("username"))
    org.junit.Assert.assertEquals("Official updates", json.getString("description"))
    assertTrue(json.isNull("avatar_url"))
    org.junit.Assert.assertEquals("private", json.getString("visibility"))
    assertTrue(json.getBoolean("is_private"))
  }
}
