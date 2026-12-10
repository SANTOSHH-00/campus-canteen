package com.kadalisantosh.quickbite

import com.kadalisantosh.quickbite.util.NetworkMonitor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackendConnectivityTest {

  @Test
  fun testBackendConnectionStateTransitions() {
    // When backend marks disconnected
    NetworkMonitor.markBackendDisconnected("Backend down from cron check failure")
    assertFalse(NetworkMonitor.isBackendConnected.value)
    assertFalse(NetworkMonitor.isOnline.value)

    // When backend marks connected
    NetworkMonitor.markBackendConnected()
    assertTrue(NetworkMonitor.isBackendConnected.value)
  }
}
