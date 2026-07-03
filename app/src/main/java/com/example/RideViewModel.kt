package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

enum class UserRole {
    NONE, PASSENGER, DRIVER
}

enum class RideStatus {
    ROLE_SELECTION,
    PASSENGER_BOOKING,
    FINDING_DRIVER,
    TRACKING_PICKUP, // Driver is coming to pickup
    TRACKING_TRIP,   // Passenger is on the trip
    RIDE_COMPLETED,
    DRIVER_OFFLINE,
    DRIVER_ONLINE,
    DRIVER_REQUEST,  // Driver received a mock request
    DRIVER_DRIVING_PICKUP,
    DRIVER_DRIVING_TRIP,
    DRIVER_TRIP_COMPLETE
}

enum class VehicleType(val displayName: String, val baseFare: Float, val perKmRate: Float, val etaMins: Int) {
    BIKE("Raidas Bike", 15f, 8f, 2),
    AUTO("Raidas Auto", 25f, 12f, 4),
    CAR("Raidas Car", 50f, 18f, 5)
}

enum class TipOption {
    NONE, TEN_PERCENT, TWENTY_PERCENT, CUSTOM
}

data class Landmark(val id: String, val name: String, val x: Float, val y: Float, val lat: Double = 0.0, val lng: Double = 0.0)

data class Driver(
    val name: String,
    val rating: Float,
    val vehicleNo: String,
    val vehicleModel: String,
    val phone: String,
    val avatarInitials: String
)

class RideViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedPrefs = application.getSharedPreferences("raidas_prefs", Context.MODE_PRIVATE)

    private val _currentLanguage = MutableStateFlow(sharedPrefs.getString("app_lang", "en") ?: "en")
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    fun setLanguage(lang: String) {
        _currentLanguage.value = lang
        sharedPrefs.edit().putString("app_lang", lang).apply()
    }

    private val database = AppDatabase.getDatabase(application)
    private val repository = RideHistoryRepository(database.rideHistoryDao())
    private val savedAddressRepository = SavedAddressRepository(database.savedAddressDao())
    private val paymentMethodRepository = PaymentMethodRepository(database.paymentMethodDao())

    private val _rideHistory = MutableStateFlow<List<RideHistoryEntity>>(emptyList())
    val rideHistory: StateFlow<List<RideHistoryEntity>> = _rideHistory.asStateFlow()

    private val _savedAddresses = MutableStateFlow<Map<String, SavedAddressEntity>>(emptyMap())
    val savedAddresses: StateFlow<Map<String, SavedAddressEntity>> = _savedAddresses.asStateFlow()

    private val _paymentMethods = MutableStateFlow<List<PaymentMethodEntity>>(emptyList())
    val paymentMethods: StateFlow<List<PaymentMethodEntity>> = _paymentMethods.asStateFlow()

    private val _selectedPaymentMethodId = MutableStateFlow<Int?>(null)
    val selectedPaymentMethodId: StateFlow<Int?> = _selectedPaymentMethodId.asStateFlow()

    private var lastInsertedRideId: Int? = null

    // Promo/Discount states
    private val _enteredPromoCode = MutableStateFlow("")
    val enteredPromoCode: StateFlow<String> = _enteredPromoCode.asStateFlow()

    private val _appliedPromoCode = MutableStateFlow<String?>(null)
    val appliedPromoCode: StateFlow<String?> = _appliedPromoCode.asStateFlow()

    private val _promoDiscountPercent = MutableStateFlow(0f)
    val promoDiscountPercent: StateFlow<Float> = _promoDiscountPercent.asStateFlow()

    private val _promoError = MutableStateFlow<String?>(null)
    val promoError: StateFlow<String?> = _promoError.asStateFlow()

    private val _promoSuccessMessage = MutableStateFlow<String?>(null)
    val promoSuccessMessage: StateFlow<String?> = _promoSuccessMessage.asStateFlow()

    // Ride Preferences states
    private val _quietRide = MutableStateFlow(sharedPrefs.getBoolean("pref_quiet_ride", false))
    val quietRide: StateFlow<Boolean> = _quietRide.asStateFlow()

    private val _noStops = MutableStateFlow(sharedPrefs.getBoolean("pref_no_stops", false))
    val noStops: StateFlow<Boolean> = _noStops.asStateFlow()

    private val _luggageAssistance = MutableStateFlow(sharedPrefs.getBoolean("pref_luggage_assistance", false))
    val luggageAssistance: StateFlow<Boolean> = _luggageAssistance.asStateFlow()

    fun toggleQuietRide() {
        val newValue = !_quietRide.value
        _quietRide.value = newValue
        sharedPrefs.edit().putBoolean("pref_quiet_ride", newValue).apply()
    }

    fun toggleNoStops() {
        val newValue = !_noStops.value
        _noStops.value = newValue
        sharedPrefs.edit().putBoolean("pref_no_stops", newValue).apply()
    }

    fun toggleLuggageAssistance() {
        val newValue = !_luggageAssistance.value
        _luggageAssistance.value = newValue
        sharedPrefs.edit().putBoolean("pref_luggage_assistance", newValue).apply()
    }

    // Refer a Friend & Ride Credits states
    private val _referralCode = MutableStateFlow("")
    val referralCode: StateFlow<String> = _referralCode.asStateFlow()

    private val _rideCredits = MutableStateFlow(sharedPrefs.getFloat("ride_credits", 0f))
    val rideCredits: StateFlow<Float> = _rideCredits.asStateFlow()

    private val _useCredits = MutableStateFlow(sharedPrefs.getBoolean("pref_use_credits", false))
    val useCredits: StateFlow<Boolean> = _useCredits.asStateFlow()

    private val _simulationMessage = MutableStateFlow<String?>(null)
    val simulationMessage: StateFlow<String?> = _simulationMessage.asStateFlow()

    fun toggleUseCredits() {
        val newValue = !_useCredits.value
        _useCredits.value = newValue
        sharedPrefs.edit().putBoolean("pref_use_credits", newValue).apply()
    }

    fun simulateFriendSignup() {
        val currentCredits = _rideCredits.value
        val newCredits = currentCredits + 50f
        _rideCredits.value = newCredits
        sharedPrefs.edit().putFloat("ride_credits", newCredits).apply()
        _simulationMessage.value = "Success! Friend signed up. You earned ₹50 credits!"
        viewModelScope.launch {
            delay(4000)
            if (_simulationMessage.value == "Success! Friend signed up. You earned ₹50 credits!") {
                _simulationMessage.value = null
            }
        }
    }

    fun clearSimulationMessage() {
        _simulationMessage.value = null
    }

    fun getAppliedCreditsAmount(type: VehicleType): Float {
        if (!_useCredits.value) return 0f
        val fare = getFareEstimation(type) + getTipAmount(type)
        return minOf(_rideCredits.value, fare)
    }

    // Tipping states
    private val _selectedTipOption = MutableStateFlow(TipOption.NONE)
    val selectedTipOption: StateFlow<TipOption> = _selectedTipOption.asStateFlow()

    private val _customTipAmount = MutableStateFlow("")
    val customTipAmount: StateFlow<String> = _customTipAmount.asStateFlow()

    // Preset landmarks in Bengaluru, India
    val landmarks = listOf(
        Landmark("1", "Indiranagar Metro Station", 25f, 35f, 12.9784, 77.6408),
        Landmark("2", "Koramangala Sony Signal", 35f, 75f, 12.9372, 77.6269),
        Landmark("3", "MG Road Boulevard", 50f, 20f, 12.9754, 77.6041),
        Landmark("4", "Whitefield IT Park", 85f, 50f, 12.9806, 77.7303),
        Landmark("5", "Kempegowda Int'l Airport", 65f, 10f, 13.1989, 77.7068)
    )

    private val _currentRole = MutableStateFlow(UserRole.NONE)
    val currentRole: StateFlow<UserRole> = _currentRole.asStateFlow()

    private val _rideStatus = MutableStateFlow(RideStatus.ROLE_SELECTION)
    val rideStatus: StateFlow<RideStatus> = _rideStatus.asStateFlow()

    // Passenger booking selections
    private val _pickupLandmark = MutableStateFlow<Landmark?>(null)
    val pickupLandmark: StateFlow<Landmark?> = _pickupLandmark.asStateFlow()

    private val _destLandmark = MutableStateFlow<Landmark?>(null)
    val destLandmark: StateFlow<Landmark?> = _destLandmark.asStateFlow()

    private val _selectedVehicle = MutableStateFlow(VehicleType.BIKE)
    val selectedVehicle: StateFlow<VehicleType> = _selectedVehicle.asStateFlow()

    // Tracking states
    private val _driverX = MutableStateFlow(0f)
    val driverX: StateFlow<Float> = _driverX.asStateFlow()

    private val _driverY = MutableStateFlow(0f)
    val driverY: StateFlow<Float> = _driverY.asStateFlow()

    private val _driverLat = MutableStateFlow(0.0)
    val driverLat: StateFlow<Double> = _driverLat.asStateFlow()

    private val _driverLng = MutableStateFlow(0.0)
    val driverLng: StateFlow<Double> = _driverLng.asStateFlow()

    private val _currentEta = MutableStateFlow(0)
    val currentEta: StateFlow<Int> = _currentEta.asStateFlow()

    private val _currentDistance = MutableStateFlow(0f)
    val currentDistance: StateFlow<Float> = _currentDistance.asStateFlow()

    private val _currentSpeed = MutableStateFlow(0)
    val currentSpeed: StateFlow<Int> = _currentSpeed.asStateFlow()

    private val _assignedDriver = MutableStateFlow<Driver?>(null)
    val assignedDriver: StateFlow<Driver?> = _assignedDriver.asStateFlow()

    // Emergency SOS states
    private val _isSosModalVisible = MutableStateFlow(false)
    val isSosModalVisible: StateFlow<Boolean> = _isSosModalVisible.asStateFlow()

    private val _isSosAlertActive = MutableStateFlow(false)
    val isSosAlertActive: StateFlow<Boolean> = _isSosAlertActive.asStateFlow()

    // Interactive ride simulation job
    private var trackingJob: Job? = null

    init {
        var code = sharedPrefs.getString("user_referral_code", "") ?: ""
        if (code.isEmpty()) {
            val randomPart = (1..5).map { (('A'..'Z') + ('0'..'9')).random() }.joinToString("")
            code = "RAIDAS-$randomPart"
            sharedPrefs.edit().putString("user_referral_code", code).apply()
        }
        _referralCode.value = code

        // Set default selections
        _pickupLandmark.value = landmarks[0]
        _destLandmark.value = landmarks[1]

        // Observe ride history reactively
        viewModelScope.launch {
            repository.allRides.collect { rides ->
                _rideHistory.value = rides
            }
        }

        // Observe saved addresses reactively
        viewModelScope.launch {
            savedAddressRepository.allAddresses.collect { list ->
                _savedAddresses.value = list.associateBy { it.type }
            }
        }

        // Observe and prepopulate payment methods
        viewModelScope.launch {
            paymentMethodRepository.allPaymentMethods.collect { list ->
                if (list.isEmpty()) {
                    paymentMethodRepository.insert(PaymentMethodEntity(
                        type = "CARD",
                        providerOrBank = "HDFC Bank (Visa)",
                        credentialValue = "**** 4321",
                        cardHolderName = "Mustakim Shakh",
                        expiryDate = "09/29",
                        isDefault = true
                    ))
                    paymentMethodRepository.insert(PaymentMethodEntity(
                        type = "UPI",
                        providerOrBank = "Google Pay",
                        credentialValue = "mustakim@okaxis",
                        isDefault = false
                    ))
                    paymentMethodRepository.insert(PaymentMethodEntity(
                        type = "WALLET",
                        providerOrBank = "Paytm Wallet",
                        credentialValue = "+91 9876543210",
                        isDefault = false
                    ))
                } else {
                    _paymentMethods.value = list
                    if (_selectedPaymentMethodId.value == null) {
                        _selectedPaymentMethodId.value = list.firstOrNull { it.isDefault }?.id ?: list.firstOrNull()?.id
                    }
                }
            }
        }
    }

    private fun saveCurrentRide(role: UserRole) {
        viewModelScope.launch {
            val pickup = _pickupLandmark.value?.name ?: "Unknown"
            val dest = _destLandmark.value?.name ?: "Unknown"
            val vehicle = _selectedVehicle.value
            val baseFare = getFareEstimation(vehicle)
            val tip = getTipAmount(vehicle)
            val baseTotal = baseFare + tip

            val appliedCredits = if (_useCredits.value) {
                val applied = minOf(_rideCredits.value, baseTotal)
                val remaining = _rideCredits.value - applied
                _rideCredits.value = remaining
                sharedPrefs.edit().putFloat("ride_credits", remaining).apply()
                applied
            } else {
                0f
            }

            val fare = (baseTotal - appliedCredits).coerceAtLeast(0f)
            val distance = getTripDistance()
            val driver = _assignedDriver.value

            val sdf = java.text.SimpleDateFormat("MMM dd, yyyy, hh:mm a", java.util.Locale.getDefault())
            val currentDate = sdf.format(java.util.Date())

            val entity = RideHistoryEntity(
                date = currentDate,
                pickupName = pickup,
                destinationName = dest,
                vehicleName = vehicle.displayName,
                totalFare = fare,
                distance = distance,
                driverName = driver?.name ?: "Captain (Assigned)",
                driverVehicleNo = driver?.vehicleNo ?: "KA-01-M-XXXX",
                userRole = role.name,
                tipAmount = tip
            )
            val insertedId = repository.insert(entity)
            lastInsertedRideId = insertedId.toInt()
        }
    }

    fun submitRideRatingAndReview(rating: Int, reviewText: String?) {
        val rideId = lastInsertedRideId
        if (rideId != null) {
            viewModelScope.launch {
                repository.updateRating(rideId, rating, reviewText)
            }
        }
    }

    fun clearRideHistory() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    fun selectRole(role: UserRole) {
        _currentRole.value = role
        clearPromoCode()
        clearTipping()
        when (role) {
            UserRole.NONE -> _rideStatus.value = RideStatus.ROLE_SELECTION
            UserRole.PASSENGER -> _rideStatus.value = RideStatus.PASSENGER_BOOKING
            UserRole.DRIVER -> _rideStatus.value = RideStatus.DRIVER_OFFLINE
        }
    }

    fun setEnteredPromoCode(code: String) {
        _enteredPromoCode.value = code
        _promoError.value = null
    }

    fun applyPromoCode(code: String) {
        val trimmed = code.trim().uppercase()
        if (trimmed.isEmpty()) {
            _promoError.value = "Promo code cannot be empty"
            return
        }
        when (trimmed) {
            "RAIDAS50" -> {
                _appliedPromoCode.value = trimmed
                _promoDiscountPercent.value = 0.50f
                _promoSuccessMessage.value = "Promo code 'RAIDAS50' applied! 50% discount on this ride."
                _promoError.value = null
            }
            "SAVE20" -> {
                _appliedPromoCode.value = trimmed
                _promoDiscountPercent.value = 0.20f
                _promoSuccessMessage.value = "Promo code 'SAVE20' applied! 20% discount on this ride."
                _promoError.value = null
            }
            "FREECOMMUTE" -> {
                _appliedPromoCode.value = trimmed
                _promoDiscountPercent.value = 1.00f
                _promoSuccessMessage.value = "Promo code 'FREECOMMUTE' applied! Enjoy 100% discount!"
                _promoError.value = null
            }
            "BENGALURU" -> {
                _appliedPromoCode.value = trimmed
                _promoDiscountPercent.value = 0.30f
                _promoSuccessMessage.value = "Promo code 'BENGALURU' applied! 30% discount on this ride."
                _promoError.value = null
            }
            else -> {
                _promoError.value = "Invalid promo code. Try RAIDAS50 or SAVE20"
                _promoSuccessMessage.value = null
                _appliedPromoCode.value = null
                _promoDiscountPercent.value = 0.0f
            }
        }
    }

    fun clearPromoCode() {
        _enteredPromoCode.value = ""
        _appliedPromoCode.value = null
        _promoDiscountPercent.value = 0f
        _promoError.value = null
        _promoSuccessMessage.value = null
    }

    fun clearTipping() {
        _selectedTipOption.value = TipOption.NONE
        _customTipAmount.value = ""
    }

    fun setPickup(landmark: Landmark) {
        _pickupLandmark.value = landmark
    }

    fun setDestination(landmark: Landmark) {
        _destLandmark.value = landmark
    }

    fun saveAddress(type: String, landmark: Landmark) {
        viewModelScope.launch {
            savedAddressRepository.insert(
                SavedAddressEntity(
                    type = type,
                    landmarkId = landmark.id,
                    landmarkName = landmark.name
                )
            )
        }
    }

    fun removeAddress(type: String) {
        viewModelScope.launch {
            savedAddressRepository.delete(type)
        }
    }

    fun setVehicleType(type: VehicleType) {
        _selectedVehicle.value = type
    }

    // Dynamic distance calculation
    fun getTripDistance(): Float {
        val pickup = _pickupLandmark.value ?: return 0f
        val dest = _destLandmark.value ?: return 0f
        val dx = pickup.x - dest.x
        val dy = pickup.y - dest.y
        val raw = sqrt(dx * dx + dy * dy)
        // Convert virtual coordinate scale to realistic Indian urban distance
        return (raw * 0.35f).coerceAtLeast(1.8f)
    }

    fun getFareBaseEstimation(type: VehicleType): Float {
        val distance = getTripDistance()
        return type.baseFare + (distance * type.perKmRate)
    }

    fun getFareEstimation(type: VehicleType): Float {
        val base = getFareBaseEstimation(type)
        val discount = base * _promoDiscountPercent.value
        return (base - discount).coerceAtLeast(0f)
    }

    fun getTipAmount(type: VehicleType): Float {
        val baseFare = getFareEstimation(type)
        return when (_selectedTipOption.value) {
            TipOption.NONE -> 0f
            TipOption.TEN_PERCENT -> (baseFare * 0.10f)
            TipOption.TWENTY_PERCENT -> (baseFare * 0.20f)
            TipOption.CUSTOM -> {
                val parsed = _customTipAmount.value.toFloatOrNull() ?: 0f
                parsed
            }
        }
    }

    fun getFinalFareWithTip(type: VehicleType): Float {
        val baseTotal = getFareEstimation(type) + getTipAmount(type)
        val appliedCredits = getAppliedCreditsAmount(type)
        return (baseTotal - appliedCredits).coerceAtLeast(0f)
    }

    fun setTipOption(option: TipOption) {
        _selectedTipOption.value = option
    }

    fun setCustomTipAmount(amount: String) {
        val filtered = amount.filter { it.isDigit() }
        _customTipAmount.value = filtered
    }

    fun confirmBooking() {
        if (_pickupLandmark.value == _destLandmark.value) return // Avoid same point bookings
        
        _rideStatus.value = RideStatus.FINDING_DRIVER
        viewModelScope.launch {
            delay(3000) // Matchmaking delay

            // Select driver based on vehicle type
            val driver = when (_selectedVehicle.value) {
                VehicleType.BIKE -> Driver("Arjun Singh", 4.9f, "KA-03-HA-4512", "Yellow Pulsar 150", "+91 98765 43210", "AS")
                VehicleType.AUTO -> Driver("Priya Patel", 4.8f, "KA-05-EJ-8890", "Bajaj Auto RE", "+91 91234 56789", "PP")
                VehicleType.CAR -> Driver("Amit Sharma", 4.7f, "KA-01-MZ-2023", "Maruti Swift Dzire", "+91 99887 76655", "AS")
            }
            _assignedDriver.value = driver
            startTrackingSimulation()
        }
    }

    fun cancelRide() {
        trackingJob?.cancel()
        _isSosAlertActive.value = false
        _isSosModalVisible.value = false
        _rideStatus.value = RideStatus.PASSENGER_BOOKING
        clearPromoCode()
        clearTipping()
    }

    fun scheduleRideForLater(scheduledDateTime: String) {
        viewModelScope.launch {
            val pickup = _pickupLandmark.value?.name ?: "Unknown"
            val dest = _destLandmark.value?.name ?: "Unknown"
            val vehicle = _selectedVehicle.value
            val baseFare = getFareEstimation(vehicle)
            val tip = getTipAmount(vehicle)
            val baseTotal = baseFare + tip

            val appliedCredits = if (_useCredits.value) {
                val applied = minOf(_rideCredits.value, baseTotal)
                val remaining = _rideCredits.value - applied
                _rideCredits.value = remaining
                sharedPrefs.edit().putFloat("ride_credits", remaining).apply()
                applied
            } else {
                0f
            }

            val fare = (baseTotal - appliedCredits).coerceAtLeast(0f)
            val distance = getTripDistance()

            val entity = RideHistoryEntity(
                date = scheduledDateTime,
                pickupName = pickup,
                destinationName = dest,
                vehicleName = vehicle.displayName,
                totalFare = fare,
                distance = distance,
                driverName = "Scheduled Ride",
                driverVehicleNo = "Pending Assignment",
                userRole = UserRole.PASSENGER.name,
                tipAmount = tip,
                isScheduled = true
            )
            repository.insert(entity)
            clearTipping()
        }
    }

    fun cancelScheduledRide(rideId: Int) {
        viewModelScope.launch {
            repository.delete(rideId)
        }
    }

    // Map simulation
    private fun startTrackingSimulation() {
        trackingJob?.cancel()
        trackingJob = viewModelScope.launch {
            val pickup = _pickupLandmark.value ?: return@launch
            val dest = _destLandmark.value ?: return@launch

            // 1. Driver approaches Pickup Point
            _rideStatus.value = RideStatus.TRACKING_PICKUP
            val startX = pickup.x - 20f
            val startY = pickup.y + 15f
            val startLat = pickup.lat - 0.015
            val startLng = pickup.lng - 0.015
            _driverX.value = startX
            _driverY.value = startY
            _driverLat.value = startLat
            _driverLng.value = startLng
            _currentEta.value = _selectedVehicle.value.etaMins
            _currentDistance.value = 1.5f
            _currentSpeed.value = 32

            val pickupSteps = 15
            for (i in 1..pickupSteps) {
                delay(800)
                val fraction = i.toFloat() / pickupSteps
                _driverX.value = startX + (pickup.x - startX) * fraction
                _driverY.value = startY + (pickup.y - startY) * fraction
                _driverLat.value = startLat + (pickup.lat - startLat) * fraction
                _driverLng.value = startLng + (pickup.lng - startLng) * fraction
                _currentDistance.value = (1.5f * (1f - fraction)).coerceAtLeast(0f)
                _currentEta.value = (((pickupSteps - i) * _selectedVehicle.value.etaMins) / pickupSteps).coerceAtLeast(1)
                _currentSpeed.value = (28..45).random()
            }

            // Driver arrived
            _currentDistance.value = 0f
            _currentEta.value = 0
            _currentSpeed.value = 0
            delay(1500) // Brief pause at pickup

            // 2. Active Trip to Destination
            _rideStatus.value = RideStatus.TRACKING_TRIP
            val totalDist = getTripDistance()
            val totalEta = (totalDist * 2.2f).toInt().coerceAtLeast(5)
            _currentDistance.value = totalDist
            _currentEta.value = totalEta
            _currentSpeed.value = 40

            val tripSteps = 25
            for (i in 1..tripSteps) {
                delay(800)
                val fraction = i.toFloat() / tripSteps
                _driverX.value = pickup.x + (dest.x - pickup.x) * fraction
                _driverY.value = pickup.y + (dest.y - pickup.y) * fraction
                _driverLat.value = pickup.lat + (dest.lat - pickup.lat) * fraction
                _driverLng.value = pickup.lng + (dest.lng - pickup.lng) * fraction
                _currentDistance.value = (totalDist * (1f - fraction)).coerceAtLeast(0f)
                _currentEta.value = (((tripSteps - i) * totalEta) / tripSteps).coerceAtLeast(1)
                _currentSpeed.value = (35..58).random()
            }

            // Arrived at destination
            _currentDistance.value = 0f
            _currentEta.value = 0
            _currentSpeed.value = 0
            delay(1000)
            saveCurrentRide(UserRole.PASSENGER)
            _rideStatus.value = RideStatus.RIDE_COMPLETED
        }
    }

    // Driver specific logic
    fun toggleDriverOnline() {
        if (_rideStatus.value == RideStatus.DRIVER_OFFLINE) {
            _rideStatus.value = RideStatus.DRIVER_ONLINE
            simulateIncomingRequest()
        } else {
            _rideStatus.value = RideStatus.DRIVER_OFFLINE
        }
    }

    private fun simulateIncomingRequest() {
        viewModelScope.launch {
            delay(2500)
            if (_rideStatus.value == RideStatus.DRIVER_ONLINE) {
                // Generate a randomized ride request
                val pickupIdx = (landmarks.indices).random()
                var destIdx = (landmarks.indices).random()
                while (destIdx == pickupIdx) {
                    destIdx = (landmarks.indices).random()
                }
                _pickupLandmark.value = landmarks[pickupIdx]
                _destLandmark.value = landmarks[destIdx]
                _selectedVehicle.value = VehicleType.entries.random()
                _rideStatus.value = RideStatus.DRIVER_REQUEST
            }
        }
    }

    fun acceptDriverRequest() {
        _rideStatus.value = RideStatus.DRIVER_DRIVING_PICKUP
        startDriverDriveSimulation()
    }

    fun declineDriverRequest() {
        _rideStatus.value = RideStatus.DRIVER_ONLINE
        simulateIncomingRequest()
    }

    private fun startDriverDriveSimulation() {
        trackingJob?.cancel()
        trackingJob = viewModelScope.launch {
            val pickup = _pickupLandmark.value ?: return@launch
            val dest = _destLandmark.value ?: return@launch

            // Approach passenger
            val startX = pickup.x + 25f
            val startY = pickup.y - 10f
            val startLat = pickup.lat + 0.015
            val startLng = pickup.lng + 0.015
            _driverX.value = startX
            _driverY.value = startY
            _driverLat.value = startLat
            _driverLng.value = startLng
            _currentEta.value = 3
            _currentDistance.value = 2.1f
            _currentSpeed.value = 42

            val steps = 15
            for (i in 1..steps) {
                delay(700)
                val fraction = i.toFloat() / steps
                _driverX.value = startX + (pickup.x - startX) * fraction
                _driverY.value = startY + (pickup.y - startY) * fraction
                _driverLat.value = startLat + (pickup.lat - startLat) * fraction
                _driverLng.value = startLng + (pickup.lng - startLng) * fraction
                _currentDistance.value = (2.1f * (1f - fraction)).coerceAtLeast(0f)
                _currentEta.value = (((steps - i) * 3) / steps).coerceAtLeast(1)
            }

            // Picked up
            _rideStatus.value = RideStatus.DRIVER_DRIVING_TRIP
            val totalDist = getTripDistance()
            val totalEta = (totalDist * 2.2f).toInt().coerceAtLeast(5)
            _currentDistance.value = totalDist
            _currentEta.value = totalEta

            val tripSteps = 20
            for (i in 1..tripSteps) {
                delay(700)
                val fraction = i.toFloat() / tripSteps
                _driverX.value = pickup.x + (dest.x - pickup.x) * fraction
                _driverY.value = pickup.y + (dest.y - pickup.y) * fraction
                _driverLat.value = pickup.lat + (dest.lat - pickup.lat) * fraction
                _driverLng.value = pickup.lng + (dest.lng - pickup.lng) * fraction
                _currentDistance.value = (totalDist * (1f - fraction)).coerceAtLeast(0f)
                _currentEta.value = (((tripSteps - i) * totalEta) / tripSteps).coerceAtLeast(1)
                _currentSpeed.value = (38..55).random()
            }

            saveCurrentRide(UserRole.DRIVER)
            _rideStatus.value = RideStatus.DRIVER_TRIP_COMPLETE
        }
    }

    fun finishDriverTrip() {
        trackingJob?.cancel()
        _rideStatus.value = RideStatus.DRIVER_ONLINE
        simulateIncomingRequest()
    }

    // SOS Functions
    fun showSosModal() {
        _isSosModalVisible.value = true
    }

    fun hideSosModal() {
        _isSosModalVisible.value = false
    }

    fun triggerSosAlert() {
        _isSosModalVisible.value = false
        _isSosAlertActive.value = true
    }

    fun cancelSosAlert() {
        _isSosAlertActive.value = false
    }

    // Payment Methods Functions
    fun addPaymentMethod(
        type: String,
        provider: String,
        credential: String,
        cardHolder: String? = null,
        expiry: String? = null
    ) {
        viewModelScope.launch {
            val paymentMethod = PaymentMethodEntity(
                type = type,
                providerOrBank = provider,
                credentialValue = credential,
                cardHolderName = cardHolder,
                expiryDate = expiry,
                isDefault = _paymentMethods.value.isEmpty()
            )
            paymentMethodRepository.insert(paymentMethod)
        }
    }

    fun deletePaymentMethod(id: Int) {
        viewModelScope.launch {
            paymentMethodRepository.delete(id)
            if (_selectedPaymentMethodId.value == id) {
                val remaining = _paymentMethods.value.filter { it.id != id }
                _selectedPaymentMethodId.value = remaining.firstOrNull { it.isDefault }?.id ?: remaining.firstOrNull()?.id
            }
        }
    }

    fun selectPaymentMethod(id: Int) {
        _selectedPaymentMethodId.value = id
    }

    fun setDefaultPaymentMethod(id: Int) {
        viewModelScope.launch {
            paymentMethodRepository.setDefault(id)
        }
    }
}
