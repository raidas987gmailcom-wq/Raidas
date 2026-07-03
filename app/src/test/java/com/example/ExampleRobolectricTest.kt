package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    assertEquals("Raidas", appName)
  }

  @Test
  fun `test default ride preferences are disabled`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = RideViewModel(application)

    assertFalse(viewModel.quietRide.value)
    assertFalse(viewModel.noStops.value)
    assertFalse(viewModel.luggageAssistance.value)
  }

  @Test
  fun `test toggle ride preferences updates states`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = RideViewModel(application)

    // Toggle on
    viewModel.toggleQuietRide()
    assertTrue(viewModel.quietRide.value)

    viewModel.toggleNoStops()
    assertTrue(viewModel.noStops.value)

    viewModel.toggleLuggageAssistance()
    assertTrue(viewModel.luggageAssistance.value)

    // Toggle off
    viewModel.toggleQuietRide()
    assertFalse(viewModel.quietRide.value)
  }

  @Test
  fun `test ride preferences are persisted in shared preferences`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    
    // Clear any previous values from prefs to have a clean slate
    val sharedPrefs = application.getSharedPreferences("raidas_prefs", Context.MODE_PRIVATE)
    sharedPrefs.edit().clear().apply()

    // 1st ViewModel Instance: set preferences
    val viewModel1 = RideViewModel(application)
    viewModel1.toggleQuietRide()
    viewModel1.toggleLuggageAssistance()

    assertTrue(viewModel1.quietRide.value)
    assertFalse(viewModel1.noStops.value)
    assertTrue(viewModel1.luggageAssistance.value)

    // 2nd ViewModel Instance: verify preferences are loaded from storage
    val viewModel2 = RideViewModel(application)
    assertTrue(viewModel2.quietRide.value)
    assertFalse(viewModel2.noStops.value)
    assertTrue(viewModel2.luggageAssistance.value)
  }

  @Test
  fun `test referral code generation on init`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = RideViewModel(application)

    val code = viewModel.referralCode.value
    assertTrue(code.startsWith("RAIDAS-"))
    assertEquals(12, code.length) // "RAIDAS-" (7 chars) + 5 random chars = 12 chars
  }

  @Test
  fun `test simulate friend signup increases credit balance`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = RideViewModel(application)

    val initialCredits = viewModel.rideCredits.value
    viewModel.simulateFriendSignup()
    
    val newCredits = viewModel.rideCredits.value
    assertEquals(initialCredits + 50f, newCredits, 0.01f)
  }

  @Test
  fun `test use credits toggle updates states`() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = RideViewModel(application)

    assertFalse(viewModel.useCredits.value)
    viewModel.toggleUseCredits()
    assertTrue(viewModel.useCredits.value)
  }
}
