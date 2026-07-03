package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RaidasApp()
                }
            }
        }
    }
}

@Composable
fun RaidasApp(viewModel: RideViewModel = viewModel()) {
    val currentRole by viewModel.currentRole.collectAsState()
    val rideStatus by viewModel.rideStatus.collectAsState()
    val isSosAlertActive by viewModel.isSosAlertActive.collectAsState()
    val isSosModalVisible by viewModel.isSosModalVisible.collectAsState()
    val rideHistory by viewModel.rideHistory.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    var showHistoryDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showFareEstimatorDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_scaffold"),
        topBar = {
            RaidasHeader(
                currentRole = currentRole,
                rideStatus = rideStatus,
                currentLanguage = currentLanguage,
                onLanguageChange = { viewModel.setLanguage(it) },
                onBack = {
                    viewModel.cancelRide()
                    viewModel.selectRole(UserRole.NONE)
                },
                onShowHistory = { showHistoryDialog = true }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Screen switching container
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth > 600.dp

                AnimatedContent(
                    targetState = currentRole,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(400)) togetherWith fadeOut(animationSpec = tween(400))
                    },
                    label = "role_navigation"
                ) { role ->
                    when (role) {
                        UserRole.NONE -> {
                            RoleSelectionScreen(
                                currentLanguage = currentLanguage,
                                onSelectPassenger = { viewModel.selectRole(UserRole.PASSENGER) },
                                onSelectDriver = { viewModel.selectRole(UserRole.DRIVER) },
                                onOpenFareEstimator = { showFareEstimatorDialog = true }
                            )
                        }
                        UserRole.PASSENGER -> {
                            PassengerFlowScreen(
                                viewModel = viewModel,
                                isWideScreen = isWideScreen,
                                onScheduleClick = { showScheduleDialog = true },
                                onOpenFareEstimator = { showFareEstimatorDialog = true }
                            )
                        }
                        UserRole.DRIVER -> {
                            DriverFlowScreen(
                                viewModel = viewModel,
                                isWideScreen = isWideScreen
                            )
                        }
                    }
                }
            }

            // Global SOS Alert overlay (flashing red boundary warning)
            if (isSosAlertActive) {
                SosActiveOverlay(
                    onDismiss = { viewModel.cancelSosAlert() }
                )
            }

            // Global SOS confirmation modal
            if (isSosModalVisible) {
                SosConfirmDialog(
                    onConfirm = {
                        viewModel.triggerSosAlert()
                        Toast.makeText(context, "SOS ALERT DISPATCHED!", Toast.LENGTH_LONG).show()
                    },
                    onDismiss = { viewModel.hideSosModal() }
                )
            }

            if (showHistoryDialog) {
                RideHistoryDialog(
                    history = rideHistory,
                    viewModel = viewModel,
                    onDismiss = { showHistoryDialog = false },
                    onClearAll = { viewModel.clearRideHistory() }
                )
            }

            val selectedVehicle by viewModel.selectedVehicle.collectAsState()
            val totalFare = viewModel.getFinalFareWithTip(selectedVehicle)

            if (showScheduleDialog) {
                ScheduleLaterDialog(
                    vehicle = selectedVehicle,
                    fare = totalFare,
                    onDismiss = { showScheduleDialog = false },
                    onSchedule = { scheduledTime ->
                        viewModel.scheduleRideForLater(scheduledTime)
                        showScheduleDialog = false
                        Toast.makeText(context, "Ride scheduled for: $scheduledTime", Toast.LENGTH_LONG).show()
                    }
                )
            }

            if (showFareEstimatorDialog) {
                FareEstimatorDialog(
                    viewModel = viewModel,
                    onDismiss = { showFareEstimatorDialog = false },
                    onBookRide = { pickup, dest, vehicle ->
                        viewModel.setPickup(pickup)
                        viewModel.setDestination(dest)
                        viewModel.setVehicleType(vehicle)
                        showFareEstimatorDialog = false
                        viewModel.selectRole(UserRole.PASSENGER)
                        Toast.makeText(context, "Route selected! Confirm your booking.", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaidasHeader(
    currentRole: UserRole,
    rideStatus: RideStatus,
    currentLanguage: String,
    onLanguageChange: (String) -> Unit,
    onBack: () -> Unit,
    onShowHistory: () -> Unit
) {
    var showLanguageMenu by remember { mutableStateOf(false) }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Navigation,
                        contentDescription = "Logo icon",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "Raidas",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = when (currentRole) {
                            UserRole.PASSENGER -> Locales.t("passenger_mode", currentLanguage)
                            UserRole.DRIVER -> Locales.t("captain_mode", currentLanguage)
                            else -> Locales.t("city_commute", currentLanguage)
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        navigationIcon = {
            if (currentRole != UserRole.NONE) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back arrow button"
                    )
                }
            }
        },
        actions = {
            if (currentRole == UserRole.PASSENGER &&
                (rideStatus == RideStatus.TRACKING_PICKUP || rideStatus == RideStatus.TRACKING_TRIP)
            ) {
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.2f),
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .testTag("passenger_cancel_ride")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancel",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Locales.t("cancel_ride", currentLanguage), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else if (currentRole == UserRole.PASSENGER && rideStatus == RideStatus.PASSENGER_BOOKING) {
                IconButton(
                    onClick = onShowHistory,
                    modifier = Modifier.testTag("ride_history_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = "Ride History",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Always show the Translate Toggle
            Box {
                IconButton(
                    onClick = { showLanguageMenu = true },
                    modifier = Modifier.testTag("language_switcher_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = "Switch Language",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                DropdownMenu(
                    expanded = showLanguageMenu,
                    onDismissRequest = { showLanguageMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    DropdownMenuItem(
                        text = { Text("English", fontWeight = if (currentLanguage == "en") FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onLanguageChange("en")
                            showLanguageMenu = false
                        },
                        modifier = Modifier.testTag("lang_en")
                    )
                    DropdownMenuItem(
                        text = { Text("ಕನ್ನಡ (Kannada)", fontWeight = if (currentLanguage == "kn") FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onLanguageChange("kn")
                            showLanguageMenu = false
                        },
                        modifier = Modifier.testTag("lang_kn")
                    )
                    DropdownMenuItem(
                        text = { Text("हिन्दी (Hindi)", fontWeight = if (currentLanguage == "hi") FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onLanguageChange("hi")
                            showLanguageMenu = false
                        },
                        modifier = Modifier.testTag("lang_hi")
                    )
                }
            }
        }
    )
}

@Composable
fun RoleSelectionScreen(
    currentLanguage: String,
    onSelectPassenger: () -> Unit,
    onSelectDriver: () -> Unit,
    onOpenFareEstimator: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Welcome and Slogans
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LocalTaxi,
                contentDescription = "Branding Cab Icon",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(54.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = Locales.t("tagline", currentLanguage),
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            lineHeight = 32.sp,
            modifier = Modifier.testTag("app_tagline")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = Locales.t("sub_tagline", currentLanguage),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = Locales.t("brand_description", currentLanguage),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(40.dp))

        // Role selections
        Text(
            text = Locales.t("continue_as", currentLanguage),
            fontSize = 11.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Passenger selection Card
        Card(
            onClick = onSelectPassenger,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .testTag("select_passenger_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsBike,
                        contentDescription = "Passenger icon",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Locales.t("i_want_ride", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = Locales.t("book_quick", currentLanguage),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "Forward arrow",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Driver selection Card
        Card(
            onClick = onSelectDriver,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .testTag("select_driver_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = "Driver icon",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Locales.t("i_am_driver", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = Locales.t("go_online_earn", currentLanguage),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "Forward arrow",
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // Fare Estimator selection Card
        Card(
            onClick = onOpenFareEstimator,
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .testTag("fare_estimator_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Payments,
                        contentDescription = "Fare Estimator icon",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Locales.t("fare_estimator", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = Locales.t("fare_estimator_desc", currentLanguage),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "Forward arrow",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ================= PASSENGER FLOW =================

@Composable
fun PassengerFlowScreen(
    viewModel: RideViewModel,
    isWideScreen: Boolean,
    onScheduleClick: () -> Unit,
    onOpenFareEstimator: () -> Unit
) {
    val rideStatus by viewModel.rideStatus.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    AnimatedContent(
        targetState = rideStatus,
        label = "passenger_state_anim"
    ) { status ->
        when (status) {
            RideStatus.PASSENGER_BOOKING -> {
                PassengerBookingLayout(
                    viewModel = viewModel,
                    isWideScreen = isWideScreen,
                    onScheduleClick = onScheduleClick,
                    onOpenFareEstimator = onOpenFareEstimator
                )
            }
            RideStatus.FINDING_DRIVER -> {
                FindingDriverLayout(currentLanguage = currentLanguage, onCancel = { viewModel.cancelRide() })
            }
            RideStatus.TRACKING_PICKUP, RideStatus.TRACKING_TRIP -> {
                PassengerTrackingLayout(viewModel = viewModel, isWideScreen = isWideScreen)
            }
            RideStatus.RIDE_COMPLETED -> {
                RideCompletedLayout(viewModel = viewModel)
            }
            else -> {
                // Fallback / Loading
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun PassengerBookingLayout(
    viewModel: RideViewModel,
    isWideScreen: Boolean,
    onScheduleClick: () -> Unit,
    onOpenFareEstimator: () -> Unit = {}
) {
    val landmarks = viewModel.landmarks
    val selectedPickup by viewModel.pickupLandmark.collectAsState()
    val selectedDest by viewModel.destLandmark.collectAsState()
    val selectedVehicle by viewModel.selectedVehicle.collectAsState()
    val rideStatus by viewModel.rideStatus.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    val enteredPromoCode by viewModel.enteredPromoCode.collectAsState()
    val appliedPromoCode by viewModel.appliedPromoCode.collectAsState()
    val promoDiscountPercent by viewModel.promoDiscountPercent.collectAsState()
    val promoError by viewModel.promoError.collectAsState()
    val promoSuccessMessage by viewModel.promoSuccessMessage.collectAsState()

    val selectedTipOption by viewModel.selectedTipOption.collectAsState()
    val customTipAmount by viewModel.customTipAmount.collectAsState()

    val quietRide by viewModel.quietRide.collectAsState()
    val noStops by viewModel.noStops.collectAsState()
    val luggageAssistance by viewModel.luggageAssistance.collectAsState()

    val referralCode by viewModel.referralCode.collectAsState()
    val rideCredits by viewModel.rideCredits.collectAsState()
    val useCredits by viewModel.useCredits.collectAsState()
    val simulationMessage by viewModel.simulationMessage.collectAsState()

    val distance = viewModel.getTripDistance()

    var showPickupDropdown by remember { mutableStateOf(false) }
    var showDestDropdown by remember { mutableStateOf(false) }

    val content = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card selection for routing
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = Locales.t("plan_commute", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    
                    ServiceSelectionComponent(
                        selectedVehicle = selectedVehicle,
                        onVehicleSelected = { viewModel.setVehicleType(it) },
                        fareEstimation = { viewModel.getFareEstimation(it) },
                        currentLanguage = currentLanguage
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Pickup Selector
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showPickupDropdown = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pickup_selector_btn"),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = "Pickup location icon",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = selectedPickup?.name ?: Locales.t("select_pickup_hint", currentLanguage),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Dropdown indicator",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showPickupDropdown,
                            onDismissRequest = { showPickupDropdown = false },
                            modifier = Modifier.testTag("pickup_dropdown_menu")
                        ) {
                            landmarks.forEach { landmark ->
                                DropdownMenuItem(
                                    text = { Text(landmark.name, fontSize = 14.sp) },
                                    onClick = {
                                        viewModel.setPickup(landmark)
                                        showPickupDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Destination Selector
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showDestDropdown = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dest_selector_btn"),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = "Destination pin icon",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = selectedDest?.name ?: Locales.t("select_dest_hint", currentLanguage),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Dropdown indicator",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showDestDropdown,
                            onDismissRequest = { showDestDropdown = false },
                            modifier = Modifier.testTag("dest_dropdown_menu")
                        ) {
                            landmarks.forEach { landmark ->
                                DropdownMenuItem(
                                    text = { Text(landmark.name, fontSize = 14.sp) },
                                    onClick = {
                                        viewModel.setDestination(landmark)
                                        showDestDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    if (selectedPickup == selectedDest) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = Locales.t("error_different_locations", currentLanguage),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Map,
                                contentDescription = "Distance",
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Locales.t("total_distance", currentLanguage),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                            Text(
                                text = String.format("%.2f km", distance),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Saved Places quick actions
                    Text(
                        text = Locales.t("saved_places", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val savedAddresses by viewModel.savedAddresses.collectAsState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SavedPlaceItem(
                            type = "HOME",
                            label = "Home",
                            icon = Icons.Filled.Home,
                            savedEntity = savedAddresses["HOME"],
                            landmarks = landmarks,
                            onSave = { l -> viewModel.saveAddress("HOME", l) },
                            onRemove = { viewModel.removeAddress("HOME") },
                            onSelectPickup = { l -> viewModel.setPickup(l) },
                            onSelectDest = { l -> viewModel.setDestination(l) },
                            modifier = Modifier.weight(1f)
                        )
                        SavedPlaceItem(
                            type = "WORK",
                            label = "Work",
                            icon = Icons.Filled.Work,
                            savedEntity = savedAddresses["WORK"],
                            landmarks = landmarks,
                            onSave = { l -> viewModel.saveAddress("WORK", l) },
                            onRemove = { viewModel.removeAddress("WORK") },
                            onSelectPickup = { l -> viewModel.setPickup(l) },
                            onSelectDest = { l -> viewModel.setDestination(l) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Route Map Preview (Visible on mobile/compact screen)
            if (!isWideScreen) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .testTag("booking_map_preview_card")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        StylizedMap(
                            landmarks = landmarks,
                            pickup = selectedPickup,
                            destination = selectedDest,
                            driverLat = 0.0,
                            driverLng = 0.0,
                            status = rideStatus,
                            modifier = Modifier.fillMaxSize()
                        )
                        
                        // Overlay title badge
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 8.dp, bottomEnd = 8.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Map,
                                    contentDescription = "Map Preview Icon",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Locales.t("route_preview", currentLanguage),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Bottom status overlay if locations are the same (placeholder mode)
                        if (selectedPickup == selectedDest) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text(
                                        text = Locales.t("error_different_locations", currentLanguage),
                                        color = MaterialTheme.colorScheme.error,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // FARE ESTIMATOR COMPONENT
            Column {
                Text(
                    text = Locales.t("select_vehicle_title", currentLanguage),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                VehicleType.entries.forEach { vehicle ->
                    val baseFare = viewModel.getFareBaseEstimation(vehicle)
                    val estimatedFare = viewModel.getFareEstimation(vehicle)
                    val isSelected = selectedVehicle == vehicle
                    val discountActive = appliedPromoCode != null && promoDiscountPercent > 0f

                    Card(
                        onClick = { viewModel.setVehicleType(vehicle) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("fare_card_${vehicle.name}"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .background(
                                            color = when (vehicle) {
                                                VehicleType.BIKE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                VehicleType.AUTO -> Color(0xFF10B981).copy(alpha = 0.15f)
                                                VehicleType.CAR -> Color(0xFF3B82F6).copy(alpha = 0.15f)
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (vehicle) {
                                            VehicleType.BIKE -> Icons.Filled.DirectionsBike
                                            VehicleType.AUTO -> Icons.Filled.LocalTaxi
                                            VehicleType.CAR -> Icons.Filled.DirectionsCar
                                        },
                                        contentDescription = vehicle.displayName,
                                        tint = when (vehicle) {
                                            VehicleType.BIKE -> MaterialTheme.colorScheme.primary
                                            VehicleType.AUTO -> Color(0xFF10B981)
                                            VehicleType.CAR -> Color(0xFF3B82F6)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = vehicle.displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f),
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = Locales.t("mins_away", currentLanguage).format(vehicle.etaMins),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = when (vehicle) {
                                            VehicleType.BIKE -> Locales.t("vehicle_bike_desc", currentLanguage)
                                            VehicleType.AUTO -> Locales.t("vehicle_auto_desc", currentLanguage)
                                            VehicleType.CAR -> Locales.t("vehicle_car_desc", currentLanguage)
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                if (discountActive) {
                                    Text(
                                        text = String.format("₹%.0f", baseFare),
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                        style = androidx.compose.ui.text.TextStyle(textDecoration = TextDecoration.LineThrough)
                                    )
                                }
                                Text(
                                    text = String.format("₹%.0f", estimatedFare),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    color = if (discountActive) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (discountActive) Locales.t("discount_applied", currentLanguage) else Locales.t("estimated_fare_label", currentLanguage),
                                    fontSize = 10.sp,
                                    fontWeight = if (discountActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (discountActive) Color(0xFF10B981) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }

            // RIDE PREFERENCES FIELD
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("ride_preferences_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = Locales.t("ride_preferences", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // Option 1: Quiet Ride
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("quiet_ride_preference_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeOff,
                                contentDescription = "Quiet Ride Icon",
                                tint = if (quietRide) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = Locales.t("quiet_ride", currentLanguage),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = Locales.t("quiet_ride_desc", currentLanguage),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                        Switch(
                            checked = quietRide,
                            onCheckedChange = { viewModel.toggleQuietRide() },
                            modifier = Modifier.testTag("pref_quiet_ride_switch")
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    // Option 2: No Stops
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("no_stops_preference_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DoNotDisturb,
                                contentDescription = "No Stops Icon",
                                tint = if (noStops) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = Locales.t("no_stops", currentLanguage),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = Locales.t("no_stops_desc", currentLanguage),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                        Switch(
                            checked = noStops,
                            onCheckedChange = { viewModel.toggleNoStops() },
                            modifier = Modifier.testTag("pref_no_stops_switch")
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    // Option 3: Luggage Assistance
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .testTag("luggage_assistance_preference_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Work,
                                contentDescription = "Luggage Assistance Icon",
                                tint = if (luggageAssistance) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = Locales.t("luggage_assistance", currentLanguage),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = Locales.t("luggage_assistance_desc", currentLanguage),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                    lineHeight = 14.sp
                                )
                            }
                        }
                        Switch(
                            checked = luggageAssistance,
                            onCheckedChange = { viewModel.toggleLuggageAssistance() },
                            modifier = Modifier.testTag("pref_luggage_assistance_switch")
                        )
                    }
                }
            }

            // PROMO CODE FIELD
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (appliedPromoCode != null) Color(0xFF10B981).copy(alpha = 0.4f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("promo_code_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = Locales.t("apply_promo", currentLanguage),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = enteredPromoCode,
                            onValueChange = { viewModel.setEnteredPromoCode(it) },
                            placeholder = {
                                Text(
                                    text = Locales.t("enter_promo_hint", currentLanguage),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.LocalOffer,
                                    contentDescription = "Promo Icon",
                                    tint = if (appliedPromoCode != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (enteredPromoCode.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.setEnteredPromoCode("") },
                                        modifier = Modifier.testTag("clear_promo_input_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Clear,
                                            contentDescription = "Clear input",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (appliedPromoCode != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                                focusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f)
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("promo_code_input_field"),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Button(
                            onClick = { viewModel.applyPromoCode(enteredPromoCode) },
                            enabled = enteredPromoCode.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (appliedPromoCode != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("apply_promo_btn")
                        ) {
                            Text(
                                text = Locales.t("apply_btn", currentLanguage),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Display helper codes for discovery
                    if (appliedPromoCode == null && promoError == null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Try:",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                            )
                            listOf("RAIDAS50", "SAVE20", "FREECOMMUTE").forEach { code ->
                                Box(
                                    modifier = Modifier
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable {
                                            viewModel.setEnteredPromoCode(code)
                                            viewModel.applyPromoCode(code)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = code,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Success Message
                    promoSuccessMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF10B981).copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("promo_success_container")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Applied",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = msg,
                                color = Color(0xFF047857),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearPromoCode() },
                                modifier = Modifier
                                    .size(24.dp)
                                    .testTag("remove_promo_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove Code",
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Error Message
                    promoError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("promo_error_container")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Error,
                                contentDescription = "Error",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // TIPPING OPTIONS CARD
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selectedTipOption != TipOption.NONE) Color(0xFF10B981).copy(alpha = 0.4f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("tipping_options_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Locales.t("support_captain_tip", currentLanguage),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        
                        Text(
                            text = Locales.t("all_to_driver", currentLanguage),
                            fontSize = 10.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Option: None
                        TipButton(
                            label = Locales.t("no_tip", currentLanguage),
                            amountLabel = "₹0",
                            isSelected = selectedTipOption == TipOption.NONE,
                            onClick = { viewModel.setTipOption(TipOption.NONE) },
                            modifier = Modifier.weight(1f).testTag("tip_btn_none")
                        )

                        // Option: 10%
                        val tip10 = viewModel.getFareEstimation(selectedVehicle) * 0.10f
                        TipButton(
                            label = "10%",
                            amountLabel = String.format("₹%.0f", tip10),
                            isSelected = selectedTipOption == TipOption.TEN_PERCENT,
                            onClick = { viewModel.setTipOption(TipOption.TEN_PERCENT) },
                            modifier = Modifier.weight(1f).testTag("tip_btn_10")
                        )

                        // Option: 20%
                        val tip20 = viewModel.getFareEstimation(selectedVehicle) * 0.20f
                        TipButton(
                            label = "20%",
                            amountLabel = String.format("₹%.0f", tip20),
                            isSelected = selectedTipOption == TipOption.TWENTY_PERCENT,
                            onClick = { viewModel.setTipOption(TipOption.TWENTY_PERCENT) },
                            modifier = Modifier.weight(1f).testTag("tip_btn_20")
                        )

                        // Option: Custom
                        TipButton(
                            label = Locales.t("custom", currentLanguage),
                            amountLabel = if (selectedTipOption == TipOption.CUSTOM && customTipAmount.isNotEmpty()) "₹$customTipAmount" else "₹...",
                            isSelected = selectedTipOption == TipOption.CUSTOM,
                            onClick = { viewModel.setTipOption(TipOption.CUSTOM) },
                            modifier = Modifier.weight(1f).testTag("tip_btn_custom")
                        )
                    }

                    // Custom tip input field
                    if (selectedTipOption == TipOption.CUSTOM) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = customTipAmount,
                            onValueChange = { viewModel.setCustomTipAmount(it) },
                            placeholder = {
                                Text(
                                    text = Locales.t("enter_tip_hint", currentLanguage),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Text(
                                    "₹",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 12.dp, end = 2.dp)
                                )
                            },
                            trailingIcon = {
                                if (customTipAmount.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.setCustomTipAmount("") },
                                        modifier = Modifier.testTag("clear_custom_tip_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Clear,
                                            contentDescription = "Clear input",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF10B981),
                                unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                                focusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f)
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("custom_tip_input_field"),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }

            val currentBaseFare = viewModel.getFareEstimation(selectedVehicle)
            val currentTipAmount = viewModel.getTipAmount(selectedVehicle)
            val appliedCreditsAmount = viewModel.getAppliedCreditsAmount(selectedVehicle)
            val finalTotalFare = viewModel.getFinalFareWithTip(selectedVehicle)

            Spacer(modifier = Modifier.height(4.dp))

            // REFER A FRIEND & WALLET CREDIT CARD
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("refer_and_credits_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = "Refer & Earn Icon",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Locales.t("refer_and_earn", currentLanguage),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Wallet Balance display
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = "Wallet",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = String.format("₹%.2f", rideCredits),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("wallet_balance_text")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = Locales.t("refer_desc", currentLanguage),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Referral code container
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = Locales.t("your_referral_code", currentLanguage).uppercase(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                            )
                            Text(
                                text = referralCode,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("referral_code_text")
                            )
                        }

                        // Share button
                        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                        val context = LocalContext.current
                        Button(
                            onClick = {
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(referralCode))
                                Toast.makeText(context, Locales.t("copied", currentLanguage), Toast.LENGTH_SHORT).show()

                                // Mock Share via system Intent
                                val sendIntent: android.content.Intent = android.content.Intent().apply {
                                    action = android.content.Intent.ACTION_SEND
                                    putExtra(android.content.Intent.EXTRA_TEXT, "Use my Raidas referral code to get ₹50 credits: $referralCode")
                                    type = "text/plain"
                                }
                                val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                                context.startActivity(shareIntent)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("share_code_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share code",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Locales.t("share", currentLanguage),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Apply Credits Toggle (Only if credits > 0)
                    if (rideCredits > 0f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = if (useCredits) Color(0xFF10B981).copy(alpha = 0.05f) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.toggleUseCredits() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (useCredits) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "Apply Credits",
                                    tint = if (useCredits) Color(0xFF10B981) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = Locales.t("use_credits", currentLanguage),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    val appliedVal = viewModel.getAppliedCreditsAmount(selectedVehicle)
                                    if (useCredits && appliedVal > 0f) {
                                        Text(
                                            text = String.format(Locales.t("credits_applied", currentLanguage), appliedVal),
                                            fontSize = 11.sp,
                                            color = Color(0xFF047857),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Switch(
                                checked = useCredits,
                                onCheckedChange = { viewModel.toggleUseCredits() },
                                modifier = Modifier.testTag("apply_credits_switch")
                            )
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }

                    // Simulator button to earn credits easily
                    Button(
                        onClick = { viewModel.simulateFriendSignup() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                            contentColor = MaterialTheme.colorScheme.secondary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .testTag("simulate_friend_signup_btn"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.People,
                            contentDescription = "Simulate icon",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Locales.t("simulate_referral", currentLanguage),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Simulation success message banner
                    simulationMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF10B981).copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("credits_simulation_success_container")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Earned",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = msg,
                                color = Color(0xFF047857),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearSimulationMessage() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (currentTipAmount > 0f || appliedCreditsAmount > 0f || appliedPromoCode != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Locales.t("ride_fare", currentLanguage),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                    Text(
                        text = String.format("₹%.0f", currentBaseFare),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }

                if (currentTipAmount > 0f) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Locales.t("captain_tip_label", currentLanguage),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                        Text(
                            text = String.format("+ ₹%.0f", currentTipAmount),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }

                if (appliedCreditsAmount > 0f) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Locales.t("use_credits", currentLanguage),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                        Text(
                            text = String.format("- ₹%.0f", appliedCreditsAmount),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE11D48)
                        )
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // PAYMENT METHOD SELECTION CARD
            val paymentMethods by viewModel.paymentMethods.collectAsState()
            val selectedPaymentMethodId by viewModel.selectedPaymentMethodId.collectAsState()
            val selectedPaymentMethod = paymentMethods.find { it.id == selectedPaymentMethodId }
            var showPaymentDialog by remember { mutableStateOf(false) }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_method_selector_card"),
                onClick = { showPaymentDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    color = when (selectedPaymentMethod?.type) {
                                        "CARD" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        "UPI" -> Color(0xFF10B981).copy(alpha = 0.15f)
                                        "WALLET" -> Color(0xFF3B82F6).copy(alpha = 0.15f)
                                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (selectedPaymentMethod?.type) {
                                    "CARD" -> Icons.Filled.CreditCard
                                    "UPI" -> Icons.Filled.QrCode
                                    "WALLET" -> Icons.Filled.AccountBalanceWallet
                                    else -> Icons.Filled.Payments
                                },
                                contentDescription = "Payment Method Icon",
                                tint = when (selectedPaymentMethod?.type) {
                                    "CARD" -> MaterialTheme.colorScheme.primary
                                    "UPI" -> Color(0xFF10B981)
                                    "WALLET" -> Color(0xFF3B82F6)
                                    else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = selectedPaymentMethod?.providerOrBank ?: Locales.t("payment_methods", currentLanguage),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = selectedPaymentMethod?.credentialValue ?: Locales.t("select_payment_method", currentLanguage),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                    Text(
                        text = "CHANGE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("change_payment_method_btn")
                    )
                }
            }

            if (showPaymentDialog) {
                PaymentMethodsDialog(
                    viewModel = viewModel,
                    currentLanguage = currentLanguage,
                    onDismiss = { showPaymentDialog = false }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Booking action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onScheduleClick,
                    enabled = (selectedPickup != selectedDest),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("schedule_later_button"),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = "Schedule Later Icon",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Locales.t("schedule_ride", currentLanguage),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Button(
                    onClick = { viewModel.confirmBooking() },
                    enabled = (selectedPickup != selectedDest),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(54.dp)
                        .testTag("confirm_booking_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Confirm Icon"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${Locales.t("confirm", currentLanguage)} • ₹${String.format("%.0f", finalTotalFare)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (isWideScreen) {
        // Horizontal layout on wide screens
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.03f))
            ) {
                // Static Map Preview of entire roads on wide screen
                StylizedMap(
                    landmarks = landmarks,
                    pickup = selectedPickup,
                    destination = selectedDest,
                    driverLat = 0.0,
                    driverLng = 0.0,
                    status = rideStatus,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxHeight()
            ) {
                content()
            }
        }
    } else {
        // Stacked vertical on mobile
        content()
    }
}

@Composable
fun FindingDriverLayout(currentLanguage: String, onCancel: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(180.dp),
            contentAlignment = Alignment.Center
        ) {
            // Pulse circle 1
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .drawBehind {
                        drawCircle(
                            color = Color(0xFFFACC15).copy(alpha = pulseAlpha),
                            radius = (size.minDimension / 2) * pulseScale
                        )
                    }
            )

            // Pulse center icon
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Sensors,
                    contentDescription = "Radar pulsing icon",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = Locales.t("finding_captain", currentLanguage),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("finding_captain_label")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = Locales.t("searching_nearby", currentLanguage),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(48.dp))

        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
            modifier = Modifier.testTag("cancel_finding_btn")
        ) {
            Text(Locales.t("cancel", currentLanguage), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun PassengerTrackingLayout(
    viewModel: RideViewModel,
    isWideScreen: Boolean
) {
    val driverLat by viewModel.driverLat.collectAsState()
    val driverLng by viewModel.driverLng.collectAsState()
    val pickup by viewModel.pickupLandmark.collectAsState()
    val destination by viewModel.destLandmark.collectAsState()
    val status by viewModel.rideStatus.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    val eta by viewModel.currentEta.collectAsState()
    val distance by viewModel.currentDistance.collectAsState()
    val speed by viewModel.currentSpeed.collectAsState()
    val driver by viewModel.assignedDriver.collectAsState()

    val quietRide by viewModel.quietRide.collectAsState()
    val noStops by viewModel.noStops.collectAsState()
    val luggageAssistance by viewModel.luggageAssistance.collectAsState()

    val context = LocalContext.current

    val trackingControlPanel = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // Live Status Indicator
        RideActiveStatusIndicator(
            status = status,
            eta = eta,
            distance = distance,
            speed = speed,
            driver = driver,
            onCallClick = {
                driver?.let { d ->
                    Toast.makeText(context, "Calling Captain at ${d.phone}", Toast.LENGTH_SHORT).show()
                }
            },
            currentLanguage = currentLanguage,
            quietRideEnabled = quietRide,
            noStopsEnabled = noStops,
            luggageAssistanceEnabled = luggageAssistance
        )
        }
    }

    if (isWideScreen) {
        // Wide split screen
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight()
            ) {
                // Large Live Map Interface
                StylizedMap(
                    landmarks = viewModel.landmarks,
                    pickup = pickup,
                    destination = destination,
                    driverLat = driverLat,
                    driverLng = driverLng,
                    status = status,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
            ) {
                trackingControlPanel()
            }
        }
    } else {
        // Stacked mobile layout
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxWidth()
            ) {
                // Interactive GPS Map Canvas
                StylizedMap(
                    landmarks = viewModel.landmarks,
                    pickup = pickup,
                    destination = destination,
                    driverLat = driverLat,
                    driverLng = driverLng,
                    status = status,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                trackingControlPanel()
            }
        }
    }
}

@Composable
fun RideCompletedLayout(viewModel: RideViewModel) {
    val selectedPickup by viewModel.pickupLandmark.collectAsState()
    val selectedDest by viewModel.destLandmark.collectAsState()
    val selectedVehicle by viewModel.selectedVehicle.collectAsState()
    val driver by viewModel.assignedDriver.collectAsState()

    val totalFare = viewModel.getFareEstimation(selectedVehicle)

    var selectedRating by remember { mutableStateOf(5) }
    var reviewText by remember { mutableStateOf("") }
    val presetTags = listOf("Safe Driver", "Polite Captain", "Clean Vehicle", "Great Ride")
    var selectedTags by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Successful check circle
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(Color(0xFF10B981).copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Success",
                tint = Color(0xFF10B981),
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Arrived at Destination!",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Thank you for riding with Raidas.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Invoice Receipt
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "TRIP SUMMARY",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))

                // Route details
                Row(verticalAlignment = Alignment.Top) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                        Spacer(modifier = Modifier.height(20.dp))
                        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column {
                            Text("Pickup Location", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f))
                            Text(selectedPickup?.name ?: "", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("Destination Location", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f))
                            Text(selectedDest?.name ?: "", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))

                // Driver details
                driver?.let { d ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Captain", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f))
                            Text(d.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Vehicle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f))
                            Text(d.vehicleModel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))

                // Price details
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Paid via Cash / UPI", fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                        Text(selectedVehicle.displayName, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = String.format("₹%.0f", totalFare),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Rate Captain Component
        Text(
            text = "Rate your Captain",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 1..5) {
                IconButton(
                    onClick = { selectedRating = i },
                    modifier = Modifier.size(44.dp).testTag("rating_star_$i")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Star $i",
                        tint = if (i <= selectedRating) Color(0xFFFFB300) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        Text(
            text = when (selectedRating) {
                1 -> "Terrible"
                2 -> "Bad"
                3 -> "Okay"
                4 -> "Good"
                5 -> "Excellent!"
                else -> "Excellent!"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Preset Quick Tags
        Text(
            text = "What went well?",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.Start)
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
            items(presetTags) { tag ->
                val isSelected = selectedTags.contains(tag)
                Card(
                    onClick = {
                        selectedTags = if (isSelected) {
                            selectedTags - tag
                        } else {
                            selectedTags + tag
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.testTag("rating_tag_$tag")
                ) {
                    Text(
                        text = tag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Custom Review Text Field
        OutlinedTextField(
            value = reviewText,
            onValueChange = { if (it.length <= 150) reviewText = it },
            placeholder = { Text("Write a review (optional)...", fontSize = 13.sp) },
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .testTag("review_input_field"),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.15f)
            ),
            supportingText = {
                Text(
                    text = "${reviewText.length}/150",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                    fontSize = 10.sp
                )
            }
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val finalReview = buildString {
                    if (selectedTags.isNotEmpty()) {
                        append("[${selectedTags.joinToString(", ")}] ")
                    }
                    append(reviewText.trim())
                }.trim()
                viewModel.submitRideRatingAndReview(selectedRating, finalReview.takeIf { it.isNotBlank() })
                viewModel.selectRole(UserRole.NONE)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("invoice_complete_btn"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text("Submit & Finish", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ================= DRIVER FLOW =================

@Composable
fun DriverFlowScreen(
    viewModel: RideViewModel,
    isWideScreen: Boolean
) {
    val rideStatus by viewModel.rideStatus.collectAsState()

    AnimatedContent(
        targetState = rideStatus,
        label = "driver_state_anim"
    ) { status ->
        when (status) {
            RideStatus.DRIVER_OFFLINE, RideStatus.DRIVER_ONLINE -> {
                DriverDashboard(viewModel = viewModel, status = status)
            }
            RideStatus.DRIVER_REQUEST -> {
                DriverRequestModal(viewModel = viewModel)
            }
            RideStatus.DRIVER_DRIVING_PICKUP, RideStatus.DRIVER_DRIVING_TRIP -> {
                DriverDriveLayout(viewModel = viewModel, isWideScreen = isWideScreen, status = status)
            }
            RideStatus.DRIVER_TRIP_COMPLETE -> {
                DriverTripCompleteScreen(viewModel = viewModel)
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun DriverDashboard(
    viewModel: RideViewModel,
    status: RideStatus
) {
    val isOnline = status == RideStatus.DRIVER_ONLINE
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .background(
                    color = if (isOnline) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Filled.Sensors else Icons.Filled.LocalTaxi,
                contentDescription = "Status Logo",
                tint = if (isOnline) Color(0xFF10B981) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                modifier = Modifier.size(54.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = if (isOnline) Locales.t("you_are_online", currentLanguage) else Locales.t("you_are_offline", currentLanguage),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = if (isOnline) Locales.t("waiting_requests", currentLanguage) else Locales.t("go_online_desc", currentLanguage),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )

        if (isOnline) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(
                strokeWidth = 3.dp,
                color = Color(0xFF10B981),
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.height(48.dp))

        Button(
            onClick = { viewModel.toggleDriverOnline() },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("driver_online_toggle_btn"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isOnline) MaterialTheme.colorScheme.error else Color(0xFF10B981),
                contentColor = Color.White
            )
        ) {
            Text(
                text = if (isOnline) Locales.t("go_offline", currentLanguage).uppercase() else Locales.t("go_online", currentLanguage).uppercase(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DriverRequestModal(viewModel: RideViewModel) {
    val pickup by viewModel.pickupLandmark.collectAsState()
    val dest by viewModel.destLandmark.collectAsState()
    val vehicle by viewModel.selectedVehicle.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    val basePayout = viewModel.getFareEstimation(vehicle) * 0.8f
    val tip = viewModel.getTipAmount(vehicle)
    val payout = basePayout + tip
    val distance = viewModel.getTripDistance()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("driver_request_modal"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Glow tag
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(100.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = Locales.t("new_assignment", currentLanguage),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = String.format("₹%.0f", payout),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = Locales.t("net_payout", currentLanguage),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                )

                if (tip > 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF10B981).copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = String.format(Locales.t("includes_tip", currentLanguage), tip),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(16.dp))

                // Route
                Row(verticalAlignment = Alignment.Top) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                        Spacer(modifier = Modifier.height(24.dp))
                        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(Locales.t("pickup_label", currentLanguage), fontSize = 10.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f), fontWeight = FontWeight.Bold)
                            Text(pickup?.name ?: "", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text(Locales.t("drop_label", currentLanguage), fontSize = 10.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f), fontWeight = FontWeight.Bold)
                            Text(dest?.name ?: "", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Map, "Map distance indicator", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = String.format(Locales.t("total_distance_suffix", currentLanguage), distance),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DirectionsBike, "Vehicle Type", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = vehicle.displayName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.declineDriverRequest() },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("driver_decline_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                    ) {
                        Text(Locales.t("decline", currentLanguage), fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { viewModel.acceptDriverRequest() },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("driver_accept_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(Locales.t("accept", currentLanguage), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun DriverDriveLayout(
    viewModel: RideViewModel,
    isWideScreen: Boolean,
    status: RideStatus
) {
    val driverLat by viewModel.driverLat.collectAsState()
    val driverLng by viewModel.driverLng.collectAsState()
    val pickup by viewModel.pickupLandmark.collectAsState()
    val dest by viewModel.destLandmark.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    val distance by viewModel.currentDistance.collectAsState()

    val routePanel = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (status == RideStatus.DRIVER_DRIVING_PICKUP) Locales.t("heading_to_commuter", currentLanguage) else Locales.t("trip_active", currentLanguage),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (status == RideStatus.DRIVER_DRIVING_PICKUP) Locales.t("pickup_commuter_at", currentLanguage) else Locales.t("drop_passenger_at", currentLanguage),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (status == RideStatus.DRIVER_DRIVING_PICKUP) pickup?.name ?: "" else dest?.name ?: "",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(Locales.t("distance_remaining", currentLanguage), fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f))
                            Text(String.format("%.2f km", distance), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }

                        Icon(
                            imageVector = Icons.Filled.Navigation,
                            contentDescription = "GPS direction icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }

    if (isWideScreen) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight()
            ) {
                StylizedMap(
                    landmarks = viewModel.landmarks,
                    pickup = pickup,
                    destination = dest,
                    driverLat = driverLat,
                    driverLng = driverLng,
                    status = status,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.8f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
            ) {
                routePanel()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxWidth()
            ) {
                StylizedMap(
                    landmarks = viewModel.landmarks,
                    pickup = pickup,
                    destination = dest,
                    driverLat = driverLat,
                    driverLng = driverLng,
                    status = status,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                routePanel()
            }
        }
    }
}

@Composable
fun DriverTripCompleteScreen(viewModel: RideViewModel) {
    val dest by viewModel.destLandmark.collectAsState()
    val vehicle by viewModel.selectedVehicle.collectAsState()
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val basePayout = viewModel.getFareEstimation(vehicle) * 0.8f
    val tip = viewModel.getTipAmount(vehicle)
    val payout = basePayout + tip

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(Color(0xFF10B981).copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Check, "Completed", tint = Color(0xFF10B981), modifier = Modifier.size(36.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = Locales.t("trip_completed_title", currentLanguage),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = Locales.t("payout_processed", currentLanguage),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(Locales.t("earning_receipt", currentLanguage), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = String.format("₹%.2f", payout),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(Locales.t("credited_wallet", currentLanguage), fontSize = 12.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Locales.t("ride_fare_share", currentLanguage), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                    Text(String.format("₹%.2f", basePayout), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                if (tip > 0f) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(Locales.t("passenger_tip_share", currentLanguage), fontSize = 12.sp, color = Color(0xFF10B981))
                        Text(String.format("+ ₹%.2f", tip), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f))
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Locales.t("dest_reached_label", currentLanguage), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                    Text(dest?.name ?: "", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = { viewModel.finishDriverTrip() },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("driver_receipt_done_btn"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(Locales.t("go_online_again", currentLanguage), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ================= STYLIZED VEC MAP COMPONENT =================

@Composable
fun StylizedMap(
    landmarks: List<Landmark>,
    pickup: Landmark?,
    destination: Landmark?,
    driverLat: Double,
    driverLng: Double,
    status: RideStatus,
    modifier: Modifier = Modifier
) {
    // Determine bounds or center
    val center = if (pickup != null && destination != null) {
        com.google.android.gms.maps.model.LatLng((pickup.lat + destination.lat) / 2, (pickup.lng + destination.lng) / 2)
    } else {
        com.google.android.gms.maps.model.LatLng(12.9716, 77.5946)
    }
    
    val cameraPositionState = com.google.maps.android.compose.rememberCameraPositionState {
        position = com.google.android.gms.maps.model.CameraPosition.fromLatLngZoom(center, 12f)
    }
    
    // Animate camera if driver moves
    LaunchedEffect(driverLat, driverLng) {
        if (status == RideStatus.TRACKING_PICKUP || status == RideStatus.TRACKING_TRIP || status == RideStatus.DRIVER_DRIVING_TRIP || status == RideStatus.DRIVER_DRIVING_PICKUP) {
            if (driverLat != 0.0 && driverLng != 0.0) {
                cameraPositionState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLng(com.google.android.gms.maps.model.LatLng(driverLat, driverLng)))
            }
        }
    }

    com.google.maps.android.compose.GoogleMap(
        modifier = modifier.fillMaxSize().testTag("stylized_gps_map"),
        cameraPositionState = cameraPositionState,
        uiSettings = com.google.maps.android.compose.MapUiSettings(zoomControlsEnabled = false, compassEnabled = false)
    ) {
        landmarks.forEach { lm ->
            com.google.maps.android.compose.Marker(
                state = com.google.maps.android.compose.MarkerState(position = com.google.android.gms.maps.model.LatLng(lm.lat, lm.lng)),
                title = lm.name,
                icon = com.google.android.gms.maps.model.BitmapDescriptorFactory.defaultMarker(com.google.android.gms.maps.model.BitmapDescriptorFactory.HUE_AZURE)
            )
        }

        if (pickup != null && destination != null) {
            com.google.maps.android.compose.Polyline(
                points = listOf(com.google.android.gms.maps.model.LatLng(pickup.lat, pickup.lng), com.google.android.gms.maps.model.LatLng(destination.lat, destination.lng)),
                color = MaterialTheme.colorScheme.primary,
                width = 12f
            )
        }

        if (status == RideStatus.TRACKING_PICKUP || status == RideStatus.TRACKING_TRIP || status == RideStatus.DRIVER_DRIVING_TRIP || status == RideStatus.DRIVER_DRIVING_PICKUP) {
            if (driverLat != 0.0 && driverLng != 0.0) {
                com.google.maps.android.compose.Marker(
                    state = com.google.maps.android.compose.MarkerState(position = com.google.android.gms.maps.model.LatLng(driverLat, driverLng)),
                    title = "Captain",
                    icon = com.google.android.gms.maps.model.BitmapDescriptorFactory.defaultMarker(com.google.android.gms.maps.model.BitmapDescriptorFactory.HUE_YELLOW)
                )
            }
        }
    }
}

// ================= SOS MODALS & SYSTEM OVERLAYS =================

@Composable
fun SosConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("sos_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Warning safety alert",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp)
            )
        },
        title = {
            Text(
                text = "Trigger Emergency SOS?",
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = "This will immediately notify our safety team and dispatch emergency coordinates to nearest patrol responders. Play mock alert now?",
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("TRIGGER SOS ALERT", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun SosActiveOverlay(
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "sos_pulse")
    val borderAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "border_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Flash pulsing red safety borders
                drawRect(
                    color = Color(0xFFEF4444).copy(alpha = borderAlpha * 0.15f),
                    size = size
                )
            }
            .border(
                width = 8.dp,
                brush = Brush.radialGradient(
                    listOf(Color(0xFFEF4444), Color.Transparent)
                ),
                shape = androidx.compose.ui.graphics.RectangleShape
            )
            .clickable(
                onClick = {},
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .testTag("sos_active_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B1B)),
            border = BorderStroke(2.dp, Color(0xFFEF4444)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color(0xFFEF4444).copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Pulsing alert warning",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = "EMERGENCY SOS ACTIVE",
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = Color(0xFFEF4444),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Your location coords are actively synchronized. Safe contacts are alerted immediately.",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Action Call Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { /* Simulated Call */ },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Icon(Icons.Filled.Phone, "Call 112 police logo")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CALL POLICE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { /* Simulated share */ },
                        modifier = Modifier.weight(1.0f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569))
                    ) {
                        Icon(Icons.Filled.Share, "Share location link")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SHARE TRACKING", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sos_dismiss_btn"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                ) {
                    Text("DISMISS ALERT", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideHistoryDialog(
    history: List<RideHistoryEntity>,
    viewModel: RideViewModel,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    
    val filteredHistory = remember(history, searchQuery) {
        val query = searchQuery.lowercase()
        if (query.isEmpty()) {
            history
        } else {
            history.filter { 
                it.date.lowercase().contains(query) || 
                it.destinationName.lowercase().contains(query) ||
                it.pickupName.lowercase().contains(query)
            }
        }
    }
    
    val scheduledRides = remember(filteredHistory) { filteredHistory.filter { it.isScheduled } }
    val pastRides = remember(filteredHistory) { filteredHistory.filter { !it.isScheduled } }
    
    val totalSavings = remember(history) {
        history.filter { !it.isScheduled && it.userRole == "PASSENGER" }
            .sumOf { (it.totalFare * 0.35).toDouble() }
    }
    
    var selectedRide by remember { mutableStateOf<RideHistoryEntity?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(WindowInsets.safeDrawing.asPaddingValues())
            ) {
                // Top header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("history_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Go back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "Your Commute History",
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (history.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("clear_history_btn")
                        ) {
                            Text("Clear All", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    } else {
                        // Dummy spacer to balance layout
                        Spacer(modifier = Modifier.width(48.dp))
                    }
                }
                
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))

                if (history.isNotEmpty()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Search Filter
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search by date, pickup, or drop...", fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", modifier = Modifier.size(20.dp)) },
                            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("history_search"),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.15f)
                            ),
                            singleLine = true
                        )
                        
                        if (totalSavings > 0) {
                            Spacer(modifier = Modifier.height(16.dp))
                            // Summary View
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.12f)),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.size(40.dp).background(Color(0xFF10B981), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Savings, contentDescription = "Savings", tint = Color.White, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text("Total Money Saved", fontSize = 12.sp, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                                        Text(String.format("₹%.0f", totalSavings), fontSize = 20.sp, color = Color(0xFF047857), fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }

                if (history.isEmpty()) {
                    // Empty state layout
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "No History Icon",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "No Commutes Yet",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Your completed rides (Bike, Auto, or Car) will be logged here. Let's make your first booking!",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )
                    }
                } else if (filteredHistory.isEmpty()) {
                    // Empty search result
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No rides match your search.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("history_list"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (scheduledRides.isNotEmpty()) {
                            item {
                                Text(
                                    text = "SCHEDULED COMMUTES",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 4.dp, top = 8.dp)
                                )
                            }
                            items(scheduledRides) { ride ->
                                RideHistoryItem(
                                    ride = ride,
                                    onClick = { selectedRide = ride }
                                )
                            }
                        }
                        
                        if (pastRides.isNotEmpty()) {
                            item {
                                Text(
                                    text = "PAST COMMUTES",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(bottom = 4.dp, top = 12.dp)
                                )
                            }
                            items(pastRides) { ride ->
                                RideHistoryItem(
                                    ride = ride,
                                    onClick = { selectedRide = ride }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    
    selectedRide?.let { ride ->
        RideHistoryDetailDialog(
            ride = ride,
            landmarks = viewModel.landmarks,
            onDismiss = { selectedRide = null },
            onCancelClick = if (ride.isScheduled) { { viewModel.cancelScheduledRide(ride.id); selectedRide = null } } else null
        )
    }
}

@Composable
fun RideHistoryItem(
    ride: RideHistoryEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_${ride.id}")
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Date & Role Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ride.date,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )

                // Role chip / Scheduled badge
                Box(
                    modifier = Modifier
                        .background(
                            if (ride.isScheduled) {
                                Color(0xFFFF9800).copy(alpha = 0.12f)
                            } else if (ride.userRole == "PASSENGER") {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                Color(0xFF10B981).copy(alpha = 0.12f)
                            },
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (ride.isScheduled) "Scheduled" else if (ride.userRole == "PASSENGER") "Passenger" else "Captain",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (ride.isScheduled) {
                            Color(0xFFE65100)
                        } else if (ride.userRole == "PASSENGER") {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color(0xFF10B981)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Visual Route Preview (Grid + Line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Route Canvas
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(64.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.05f), RoundedCornerShape(8.dp))
                        .padding(4.dp)
                ) {
                    val lineColor = MaterialTheme.colorScheme.primary
                    val dotColor = MaterialTheme.colorScheme.error
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Draw grid background
                        val step = 12.dp.toPx()
                        for (i in 0 until (size.width / step).toInt() + 1) {
                            drawLine(
                                color = Color.Gray.copy(alpha = 0.15f),
                                start = Offset(i * step, 0f),
                                end = Offset(i * step, size.height),
                                strokeWidth = 2f
                            )
                        }
                        for (i in 0 until (size.height / step).toInt() + 1) {
                            drawLine(
                                color = Color.Gray.copy(alpha = 0.15f),
                                start = Offset(0f, i * step),
                                end = Offset(size.width, i * step),
                                strokeWidth = 2f
                            )
                        }
                        // Draw Path
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width / 2, 8.dp.toPx())
                            quadraticBezierTo(
                                size.width, size.height / 2,
                                size.width / 2, size.height - 8.dp.toPx()
                            )
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 3.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                            )
                        )
                        drawCircle(color = lineColor, radius = 5.dp.toPx(), center = Offset(size.width / 2, 8.dp.toPx()))
                        drawCircle(color = dotColor, radius = 5.dp.toPx(), center = Offset(size.width / 2, size.height - 8.dp.toPx()))
                    }
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = ride.pickupName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = ride.destinationName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f))
            Spacer(modifier = Modifier.height(12.dp))

            // Footer info: vehicle name, distance, fare
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when {
                            ride.vehicleName.contains("Bike", true) -> Icons.Filled.DirectionsBike
                            ride.vehicleName.contains("Auto", true) -> Icons.Filled.LocalTaxi
                            else -> Icons.Filled.DirectionsCar
                        },
                        contentDescription = "Vehicle Icon",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = ride.vehicleName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "•",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
                    )
                    Text(
                        text = String.format("%.1f km", ride.distance),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format("₹%.0f", ride.totalFare),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (ride.rating > 0) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Rated ${ride.rating} Stars",
                                tint = Color(0xFFFFB300),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${ride.rating}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RideHistoryDetailDialog(
    ride: RideHistoryEntity,
    landmarks: List<Landmark>,
    onDismiss: () -> Unit,
    onCancelClick: (() -> Unit)? = null
) {
    // some detailed statistics (dummy simulated data based on ride distance)
    val avgSpeed = remember(ride) { (15..35).random() } 
    val durationMins = remember(ride) { (ride.distance / avgSpeed * 60).toInt().coerceAtLeast(5) }
    
    val pickup = remember(ride, landmarks) { landmarks.find { it.name == ride.pickupName } }
    val destination = remember(ride, landmarks) { landmarks.find { it.name == ride.destinationName } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ride Details",
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                // Large Canvas Map (Interactive modal route map)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                ) {
                    val pickupLatLng = remember(ride) { pickup?.let { com.google.android.gms.maps.model.LatLng(it.lat, it.lng) } ?: com.google.android.gms.maps.model.LatLng(12.9716, 77.5946) }
                    val destLatLng = remember(ride) { destination?.let { com.google.android.gms.maps.model.LatLng(it.lat, it.lng) } ?: com.google.android.gms.maps.model.LatLng(12.9716 + (Math.random() * 0.05 - 0.025), 77.5946 + (Math.random() * 0.05 - 0.025)) }
                    val cameraPositionState = com.google.maps.android.compose.rememberCameraPositionState {
                        position = com.google.android.gms.maps.model.CameraPosition.fromLatLngZoom(pickupLatLng, 12f)
                    }
                    com.google.maps.android.compose.GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        uiSettings = com.google.maps.android.compose.MapUiSettings(zoomControlsEnabled = false, compassEnabled = false)
                    ) {
                        com.google.maps.android.compose.Marker(
                            state = com.google.maps.android.compose.MarkerState(position = pickupLatLng),
                            title = ride.pickupName
                        )
                        com.google.maps.android.compose.Marker(
                            state = com.google.maps.android.compose.MarkerState(position = destLatLng),
                            title = ride.destinationName,
                            icon = com.google.android.gms.maps.model.BitmapDescriptorFactory.defaultMarker(com.google.android.gms.maps.model.BitmapDescriptorFactory.HUE_AZURE)
                        )
                        com.google.maps.android.compose.Polyline(
                            points = listOf(pickupLatLng, destLatLng),
                            color = MaterialTheme.colorScheme.primary,
                            width = 8f
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Statistics
                Text("TRIP STATISTICS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    // duration
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Timer, contentDescription = "Duration", tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$durationMins mins", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Duration", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                    }
                    // speed
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Speed, contentDescription = "Speed", tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$avgSpeed km/h", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Avg Speed", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                    }
                    // distance
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Route, contentDescription = "Distance", tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(String.format("%.1f km", ride.distance), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Distance", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f))
                Spacer(modifier = Modifier.height(16.dp))
                
                // Driver info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Captain / Vehicle No.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                        )
                        Text(
                            text = ride.driverName ?: "Captain (Assigned)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = ride.driverVehicleNo ?: "KA-01-M-XXXX",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }

                if (ride.tipAmount > 0f) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Base Fare", fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                        Text(String.format("₹%.0f", ride.totalFare - ride.tipAmount), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Captain Tip", fontSize = 13.sp, color = Color(0xFF10B981))
                        Text(String.format("₹%.0f", ride.tipAmount), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Charged", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(String.format("₹%.0f", ride.totalFare), fontSize = 20.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                val context = LocalContext.current
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Share Ride
                    Button(
                        onClick = {
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Ride Route")
                                putExtra(android.content.Intent.EXTRA_TEXT, "Check out my ride from ${ride.pickupName} to ${ride.destinationName}!")
                            }
                            val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                            context.startActivity(shareIntent)
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    
                    // Download GPX
                    Button(
                        onClick = {
                            if (pickup != null && destination != null) {
                                val gpxContent = """
                                    <?xml version="1.0" encoding="UTF-8" standalone="no" ?>
                                    <gpx version="1.1" creator="Raidas" xmlns="http://www.topografix.com/GPX/1/1">
                                      <trk>
                                        <name>Ride from ${pickup.name} to ${destination.name}</name>
                                        <trkseg>
                                          <trkpt lat="${pickup.lat}" lon="${pickup.lng}" />
                                          <trkpt lat="${destination.lat}" lon="${destination.lng}" />
                                        </trkseg>
                                      </trk>
                                    </gpx>
                                """.trimIndent()
                                
                                val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Ride_Route.gpx")
                                    putExtra(android.content.Intent.EXTRA_TEXT, gpxContent)
                                }
                                val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                                context.startActivity(shareIntent)
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Download GPX", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("GPX", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (ride.rating > 0) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f))
                    Spacer(modifier = Modifier.height(16.dp))
                    Column {
                        Text("Your Rating & Review", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row {
                            for (star in 1..5) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = if (star <= ride.rating) Color(0xFFFFB300) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.15f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (!ride.reviewText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "\"${ride.reviewText}\"",
                                fontSize = 13.sp,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
                
                if (ride.isScheduled && onCancelClick != null) {
                    Spacer(modifier = Modifier.height(24.dp))
                    OutlinedButton(
                        onClick = onCancelClick,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cancel Scheduled Ride", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun RideActiveStatusIndicator(
    status: RideStatus,
    eta: Int,
    distance: Float,
    speed: Int,
    driver: Driver?,
    onCallClick: () -> Unit,
    currentLanguage: String = "en",
    quietRideEnabled: Boolean = false,
    noStopsEnabled: Boolean = false,
    luggageAssistanceEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Status Badge and SOS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(
                        color = if (status == RideStatus.TRACKING_PICKUP) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color(0xFF10B981).copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (status == RideStatus.TRACKING_PICKUP) Locales.t("captain_en_route", currentLanguage) else Locales.t("on_trip", currentLanguage),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (status == RideStatus.TRACKING_PICKUP) MaterialTheme.colorScheme.primary else Color(0xFF10B981)
                )
            }
            Text("SOS", fontSize = 11.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("sos_label"))
        }

        // ETA and Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = if (status == RideStatus.TRACKING_PICKUP) Locales.t("arriving_in", currentLanguage) else Locales.t("reaching_in", currentLanguage), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                Text(text = if (eta > 0) "$eta ${Locales.t("mins", currentLanguage)}" else Locales.t("arrived", currentLanguage), fontSize = 28.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            }
            // Progress Bar
            LinearProgressIndicator(
                progress = { 0.5f },
                modifier = Modifier.weight(1f).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)
            )
        }

        driver?.let { d ->
            DriverProfileCard(
                driver = d,
                onCallClick = onCallClick,
                currentLanguage = currentLanguage,
                quietRideEnabled = quietRideEnabled,
                noStopsEnabled = noStopsEnabled,
                luggageAssistanceEnabled = luggageAssistanceEnabled
            )
        }
    }
}

@Composable
fun ServiceSelectionComponent(
    selectedVehicle: VehicleType,
    onVehicleSelected: (VehicleType) -> Unit,
    fareEstimation: (VehicleType) -> Float,
    currentLanguage: String = "en"
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VehicleType.entries.forEach { type ->
            val isSelected = type == selectedVehicle
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onVehicleSelected(type) }
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = when(type) {
                            VehicleType.BIKE -> Icons.Filled.DirectionsBike
                            VehicleType.AUTO -> Icons.Filled.DirectionsCar 
                            VehicleType.CAR -> Icons.Filled.DirectionsCar
                        },
                        contentDescription = type.displayName,
                        modifier = Modifier.size(24.dp),
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = type.displayName.split(" ").last(),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        text = "${type.etaMins} min",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
fun DriverProfileCard(
    driver: Driver,
    onCallClick: () -> Unit,
    currentLanguage: String = "en",
    quietRideEnabled: Boolean = false,
    noStopsEnabled: Boolean = false,
    luggageAssistanceEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("driver_profile_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Main profile info row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar with premium gradient background & Verification badge
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = driver.avatarInitials,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    // Verified check badge overlay
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(Color(0xFF10B981), CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Verified Captain",
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Name, rating, vehicle detail
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = driver.name,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("driver_name")
                        )

                        // Rating badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("driver_rating")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Rating Star",
                                tint = Color(0xFFFBBF24), // Golden color
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = String.format("%.1f", driver.rating),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = "Vehicle Model",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = driver.vehicleModel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Authentic Karnataka Yellow taxi style license plate
                    Box(
                        modifier = Modifier
                            .background(
                                color = Color(0xFFFEF08A), // Bright yellow plate
                                shape = RoundedCornerShape(4.dp)
                            )
                            .border(1.dp, Color(0xFFCA8A04), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("driver_license_plate")
                    ) {
                        Text(
                            text = driver.vehicleNo,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B), // Dark slate gray/black text
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            // Display active ride preferences if any are enabled
            if (quietRideEnabled || noStopsEnabled || luggageAssistanceEnabled) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = Locales.t("ride_preferences", currentLanguage),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (quietRideEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pref_badge_quiet_ride")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Locales.t("quiet_ride", currentLanguage),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (noStopsEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pref_badge_no_stops")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DoNotDisturb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Locales.t("no_stops", currentLanguage),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (luggageAssistanceEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pref_badge_luggage_assistance")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Work,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = Locales.t("luggage_assistance", currentLanguage),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f))
            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons Row (with 48dp target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Message/Chat Button (48dp height constraint)
                OutlinedButton(
                    onClick = {
                        Toast.makeText(context, "Chat started with Captain ${driver.name}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("driver_message_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Chat,
                        contentDescription = "Chat icon",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Locales.t("message", currentLanguage),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Call Captain Button (48dp height constraint)
                Button(
                    onClick = onCallClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("driver_call_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Phone,
                        contentDescription = "Phone icon",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Locales.t("call_captain", currentLanguage),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TipButton(
    label: String,
    amountLabel: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF10B981).copy(alpha = 0.08f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.02f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) Color(0xFF10B981) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .height(52.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                color = if (isSelected) Color(0xFF047857) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = amountLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) Color(0xFF047857) else MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
fun ScheduleLaterDialog(
    vehicle: VehicleType,
    fare: Float,
    onDismiss: () -> Unit,
    onSchedule: (String) -> Unit
) {
    var selectedDayIndex by remember { mutableStateOf(0) }
    var selectedHour by remember { mutableStateOf(10) }
    var selectedMinute by remember { mutableStateOf(30) }
    var selectedPeriod by remember { mutableStateOf("AM") }

    val days = remember {
        val list = mutableListOf<java.util.Calendar>()
        for (i in 0..6) {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, i)
            list.add(cal)
        }
        list
    }

    val dayFormat = remember { java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()) }
    val numFormat = remember { java.text.SimpleDateFormat("dd", java.util.Locale.getDefault()) }
    val monthFormat = remember { java.text.SimpleDateFormat("MMM", java.util.Locale.getDefault()) }
    val fullDateFormat = remember { java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault()) }

    // Selected final schedule preview
    val selectedDateString = remember(selectedDayIndex, selectedHour, selectedMinute, selectedPeriod) {
        val targetCal = days[selectedDayIndex]
        val formattedDate = fullDateFormat.format(targetCal.time)
        String.format("%s, %02d:%02d %s", formattedDate, selectedHour, selectedMinute, selectedPeriod)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("schedule_later_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Schedule Ride",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Date Selection Label
                Text(
                    text = "SELECT DATE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Horizontal scroll for next 7 days
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(days.size) { index ->
                        val cal = days[index]
                        val isSelected = index == selectedDayIndex
                        val dayOfWeek = dayFormat.format(cal.time)
                        val dayNum = numFormat.format(cal.time)
                        val month = monthFormat.format(cal.time)

                        Card(
                            onClick = { selectedDayIndex = index },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .width(64.dp)
                                .height(80.dp)
                                .testTag("schedule_day_$index")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = dayOfWeek.uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = dayNum,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = month.uppercase(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Time Selection Label
                Text(
                    text = "SELECT TIME",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Hour / Minute / AM-PM Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Hour picker Column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Hour", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { if (selectedHour > 1) selectedHour-- else selectedHour = 12 },
                                modifier = Modifier.size(36.dp).testTag("hour_minus")
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Decrease", tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                text = String.format("%02d", selectedHour),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            IconButton(
                                onClick = { if (selectedHour < 12) selectedHour++ else selectedHour = 1 },
                                modifier = Modifier.size(36.dp).testTag("hour_plus")
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Increase", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    // Separator
                    Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f))

                    // Minute picker Column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Minute", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (selectedMinute >= 5) selectedMinute -= 5 else selectedMinute = 55
                                },
                                modifier = Modifier.size(36.dp).testTag("minute_minus")
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Decrease", tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                text = String.format("%02d", selectedMinute),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            IconButton(
                                onClick = {
                                    if (selectedMinute <= 50) selectedMinute += 5 else selectedMinute = 0
                                },
                                modifier = Modifier.size(36.dp).testTag("minute_plus")
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Increase", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    // AM/PM Column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Period", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.04f), RoundedCornerShape(8.dp))
                                .padding(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (selectedPeriod == "AM") MaterialTheme.colorScheme.primary else Color.Transparent,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { selectedPeriod = "AM" }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("period_am")
                            ) {
                                Text(
                                    "AM",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedPeriod == "AM") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (selectedPeriod == "PM") MaterialTheme.colorScheme.primary else Color.Transparent,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { selectedPeriod = "PM" }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("period_pm")
                            ) {
                                Text(
                                    "PM",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedPeriod == "PM") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(14.dp))

                // Summary / Confirmation Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ride Details",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = String.format("Est. ₹%.0f", fare),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${vehicle.displayName} ride, scheduled for:",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = selectedDateString,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action buttons (Cancel / Schedule)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("schedule_dialog_cancel_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Cancel", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            onSchedule(selectedDateString)
                        },
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("schedule_dialog_confirm_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Schedule", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SavedPlaceItem(
    type: String,
    label: String,
    icon: ImageVector,
    savedEntity: SavedAddressEntity?,
    landmarks: List<Landmark>,
    onSave: (Landmark) -> Unit,
    onRemove: () -> Unit,
    onSelectPickup: (Landmark) -> Unit,
    onSelectDest: (Landmark) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showOptionsDialog by remember { mutableStateOf(false) }

    val isSaved = savedEntity != null

    Card(
        onClick = {
            if (isSaved) {
                showOptionsDialog = true
            } else {
                showSaveDialog = true
            }
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSaved) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSaved) MaterialTheme.colorScheme.primary.copy(alpha = 0.04f) else MaterialTheme.colorScheme.surface
        ),
        modifier = modifier.height(64.dp).testTag("saved_place_card_${type.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (isSaved) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Text(
                    text = savedEntity?.landmarkName ?: "Not set (Tap to add)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isSaved) 0.8f else 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showSaveDialog) {
        SaveAddressDialog(
            type = label,
            landmarks = landmarks,
            onDismiss = { showSaveDialog = false },
            onSave = { landmark ->
                onSave(landmark)
                showSaveDialog = false
            }
        )
    }

    if (showOptionsDialog && savedEntity != null) {
        val associatedLandmark = landmarks.find { it.id == savedEntity.landmarkId }
        SavedAddressOptionsDialog(
            type = label,
            addressName = savedEntity.landmarkName,
            onDismiss = { showOptionsDialog = false },
            onSetPickup = {
                associatedLandmark?.let { onSelectPickup(it) }
                showOptionsDialog = false
            },
            onSetDest = {
                associatedLandmark?.let { onSelectDest(it) }
                showOptionsDialog = false
            },
            onChange = {
                showOptionsDialog = false
                showSaveDialog = true
            },
            onRemove = {
                onRemove()
                showOptionsDialog = false
            }
        )
    }
}

@Composable
fun SaveAddressDialog(
    type: String,
    landmarks: List<Landmark>,
    onDismiss: () -> Unit,
    onSave: (Landmark) -> Unit
) {
    var selectedLandmark by remember { mutableStateOf<Landmark?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("save_address_dialog_$type")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Save $type Address",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Dialog",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Select a landmark to save as your $type location:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    landmarks.forEach { landmark ->
                        val isSelected = selectedLandmark == landmark
                        Card(
                            onClick = { selectedLandmark = landmark },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("select_landmark_for_${type.lowercase()}_${landmark.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedLandmark = landmark },
                                    colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                                )
                                Text(
                                    text = landmark.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_address_cancel_btn_$type"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Cancel", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            selectedLandmark?.let { onSave(it) }
                        },
                        enabled = selectedLandmark != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_address_confirm_btn_$type"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SavedAddressOptionsDialog(
    type: String,
    addressName: String,
    onDismiss: () -> Unit,
    onSetPickup: () -> Unit,
    onSetDest: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("address_options_dialog_${type.lowercase()}")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "$type Options",
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = addressName,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Options Dialog",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Set as Pickup Button
                    Button(
                        onClick = onSetPickup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("set_as_pickup_btn_${type.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Set as Pickup", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    // Set as Destination Button
                    Button(
                        onClick = onSetDest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("set_as_dest_btn_${type.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Set as Destination", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(8.dp))

                    // Change / Edit Button
                    OutlinedButton(
                        onClick = onChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("change_address_btn_${type.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.15f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Change Address", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    // Delete / Remove Button
                    OutlinedButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("remove_address_btn_${type.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Saved Address", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentMethodsDialog(
    viewModel: RideViewModel,
    currentLanguage: String,
    onDismiss: () -> Unit
) {
    val paymentMethods by viewModel.paymentMethods.collectAsState()
    val selectedPaymentMethodId by viewModel.selectedPaymentMethodId.collectAsState()
    
    var isAddingNew by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf("CARD") } // "CARD", "UPI", "WALLET"
    
    // Form fields
    var cardNumber by remember { mutableStateOf("") }
    var cardHolder by remember { mutableStateOf("") }
    var cardExpiry by remember { mutableStateOf("") }
    var bankOrProvider by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var setAsDefault by remember { mutableStateOf(false) }
    
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(WindowInsets.safeDrawing.asPaddingValues())
            ) {
                // Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isAddingNew) {
                                isAddingNew = false
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("payment_dialog_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    
                    Text(
                        text = if (isAddingNew) Locales.t("add_payment_method", currentLanguage) else Locales.t("payment_methods", currentLanguage),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("payment_dialog_title")
                    )
                    
                    // Empty spacer to balance header
                    Box(modifier = Modifier.size(48.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))

                if (!isAddingNew) {
                    // --- LIST VIEW ---
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        if (paymentMethods.isEmpty()) {
                            // Empty State
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Payments,
                                        contentDescription = "No payment methods",
                                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f),
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = Locales.t("no_payment_methods", currentLanguage),
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(paymentMethods) { method ->
                                    val isCurrentSelected = method.id == selectedPaymentMethodId
                                    
                                    Card(
                                        onClick = {
                                            viewModel.selectPaymentMethod(method.id)
                                        },
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isCurrentSelected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        ),
                                        border = BorderStroke(
                                            width = if (isCurrentSelected) 2.dp else 1.dp,
                                            color = if (isCurrentSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                            }
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("payment_method_card_${method.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .background(
                                                            color = when (method.type) {
                                                                "CARD" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                                "UPI" -> Color(0xFF10B981).copy(alpha = 0.15f)
                                                                "WALLET" -> Color(0xFF3B82F6).copy(alpha = 0.15f)
                                                                else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                                            },
                                                            shape = RoundedCornerShape(10.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = when (method.type) {
                                                            "CARD" -> Icons.Filled.CreditCard
                                                            "UPI" -> Icons.Filled.QrCode
                                                            "WALLET" -> Icons.Filled.AccountBalanceWallet
                                                            else -> Icons.Filled.Payments
                                                        },
                                                        contentDescription = "Method icon",
                                                        tint = when (method.type) {
                                                            "CARD" -> MaterialTheme.colorScheme.primary
                                                            "UPI" -> Color(0xFF10B981)
                                                            "WALLET" -> Color(0xFF3B82F6)
                                                            else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                                        },
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(16.dp))
                                                Column {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = method.providerOrBank,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp,
                                                            color = MaterialTheme.colorScheme.onBackground
                                                        )
                                                        if (method.isDefault) {
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Box(
                                                                modifier = Modifier
                                                                    .background(
                                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                                        RoundedCornerShape(6.dp)
                                                                    )
                                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                                            ) {
                                                                Text(
                                                                    text = "DEFAULT",
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = method.credentialValue,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                                    )
                                                }
                                            }
                                            
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (!method.isDefault) {
                                                    IconButton(
                                                        onClick = {
                                                            viewModel.setDefaultPaymentMethod(method.id)
                                                        },
                                                        modifier = Modifier.testTag("set_default_btn_${method.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Star,
                                                            contentDescription = "Set default",
                                                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f),
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = "Default",
                                                        tint = Color(0xFFFBBF24),
                                                        modifier = Modifier.size(20.dp).padding(horizontal = 12.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        viewModel.deletePaymentMethod(method.id)
                                                    },
                                                    modifier = Modifier.testTag("delete_method_btn_${method.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = "Delete",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                isAddingNew = true
                                cardNumber = ""
                                cardHolder = ""
                                cardExpiry = ""
                                bankOrProvider = ""
                                upiId = ""
                                phoneNumber = ""
                                setAsDefault = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("add_payment_method_trigger_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Filled.Add, contentDescription = "Add Icon")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Locales.t("add_payment_method", currentLanguage),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    // --- ADD FORM VIEW ---
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Type selector tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("CARD", "UPI", "WALLET").forEach { type ->
                                val isSelected = selectedType == type
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedType = type }
                                        .padding(vertical = 12.dp)
                                        .testTag("type_tab_$type"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = type,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        when (selectedType) {
                            "CARD" -> {
                                OutlinedTextField(
                                    value = bankOrProvider,
                                    onValueChange = { bankOrProvider = it },
                                    label = { Text("Bank / Card Issuer (e.g. Visa, Mastercard)") },
                                    placeholder = { Text("HDFC Bank, ICICI Bank...") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_card_bank"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = cardNumber,
                                    onValueChange = { cardNumber = it.take(19).filter { char -> char.isDigit() || char == ' ' } },
                                    label = { Text(Locales.t("card_number", currentLanguage)) },
                                    placeholder = { Text("1234 5678 1234 5678") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_card_number"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedTextField(
                                        value = cardExpiry,
                                        onValueChange = { cardExpiry = it.take(5) },
                                        label = { Text(Locales.t("expiry_date", currentLanguage)) },
                                        placeholder = { Text("MM/YY") },
                                        modifier = Modifier.weight(1f).testTag("input_card_expiry"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    OutlinedTextField(
                                        value = cardHolder,
                                        onValueChange = { cardHolder = it },
                                        label = { Text(Locales.t("card_holder_name", currentLanguage)) },
                                        placeholder = { Text("John Doe") },
                                        modifier = Modifier.weight(1.5f).testTag("input_card_holder"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }
                            "UPI" -> {
                                OutlinedTextField(
                                    value = bankOrProvider,
                                    onValueChange = { bankOrProvider = it },
                                    label = { Text("UPI Provider App") },
                                    placeholder = { Text("Google Pay, PhonePe, Paytm...") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_upi_provider"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = upiId,
                                    onValueChange = { upiId = it },
                                    label = { Text(Locales.t("upi_id", currentLanguage)) },
                                    placeholder = { Text("username@bank") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_upi_id"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                            "WALLET" -> {
                                OutlinedTextField(
                                    value = bankOrProvider,
                                    onValueChange = { bankOrProvider = it },
                                    label = { Text(Locales.t("wallet_provider", currentLanguage)) },
                                    placeholder = { Text("Paytm, Amazon Pay, PhonePe...") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_wallet_provider"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = phoneNumber,
                                    onValueChange = { phoneNumber = it },
                                    label = { Text(Locales.t("phone_number", currentLanguage)) },
                                    placeholder = { Text("+91 98765 43210") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_wallet_phone"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { setAsDefault = !setAsDefault }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = setAsDefault,
                                onCheckedChange = { setAsDefault = it },
                                modifier = Modifier.testTag("checkbox_set_default")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Locales.t("set_as_default", currentLanguage),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                val isValid = when (selectedType) {
                                    "CARD" -> bankOrProvider.isNotBlank() && cardNumber.isNotBlank() && cardExpiry.isNotBlank() && cardHolder.isNotBlank()
                                    "UPI" -> bankOrProvider.isNotBlank() && upiId.isNotBlank()
                                    "WALLET" -> bankOrProvider.isNotBlank() && phoneNumber.isNotBlank()
                                    else -> false
                                }

                                if (!isValid) {
                                    Toast.makeText(context, Locales.t("invalid_payment_fields", currentLanguage), Toast.LENGTH_LONG).show()
                                    return@Button
                                }

                                val (finalCredential, finalHolder, finalExpiry) = when (selectedType) {
                                    "CARD" -> {
                                        val digits = cardNumber.filter { it.isDigit() }
                                        val last4 = if (digits.length >= 4) digits.takeLast(4) else digits
                                        val masked = "**** **** **** $last4"
                                        Triple(masked, cardHolder, cardExpiry)
                                    }
                                    "UPI" -> Triple(upiId, null, null)
                                    "WALLET" -> Triple(phoneNumber, null, null)
                                    else -> Triple("", null, null)
                                }

                                viewModel.addPaymentMethod(
                                    type = selectedType,
                                    provider = bankOrProvider,
                                    credential = finalCredential,
                                    cardHolder = finalHolder,
                                    expiry = finalExpiry
                                )

                                Toast.makeText(context, Locales.t("added_payment_success", currentLanguage), Toast.LENGTH_SHORT).show()
                                isAddingNew = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_payment_method_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = Locales.t("add_payment_method", currentLanguage),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FareEstimatorDialog(
    viewModel: RideViewModel,
    onDismiss: () -> Unit,
    onBookRide: (Landmark, Landmark, VehicleType) -> Unit
) {
    val landmarks = viewModel.landmarks
    var tempPickup by remember { mutableStateOf(landmarks[0]) }
    var tempDest by remember { mutableStateOf(landmarks[1]) }
    var selectedVehicle by remember { mutableStateOf(VehicleType.BIKE) }
    
    var showPickupDropdown by remember { mutableStateOf(false) }
    var showDestDropdown by remember { mutableStateOf(false) }
    
    val dx = tempPickup.x - tempDest.x
    val dy = tempPickup.y - tempDest.y
    val rawDist = kotlin.math.sqrt(dx * dx + dy * dy)
    val distance = (rawDist * 0.35f).coerceAtLeast(1.8f)
    
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp)
                .testTag("fare_estimator_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Payments,
                                contentDescription = "Payments icon",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = Locales.t("fare_estimator", currentLanguage),
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Description
                Text(
                    text = Locales.t("fare_estimator_desc", currentLanguage),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Route Selection Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Starting Point
                        Text(
                            text = "STARTING POINT",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showPickupDropdown = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("est_pickup_btn"),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.LocationOn,
                                            contentDescription = "Pickup icon",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(tempPickup.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = "Dropdown", modifier = Modifier.size(18.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = showPickupDropdown,
                                onDismissRequest = { showPickupDropdown = false }
                            ) {
                                landmarks.forEach { landmark ->
                                    DropdownMenuItem(
                                        text = { Text(landmark.name, fontSize = 13.sp) },
                                        onClick = {
                                            tempPickup = landmark
                                            showPickupDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                        
                        // Beautiful vertical connection visualizer
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(modifier = Modifier.width(20.dp))
                            // Simple visual vertical dashed line
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(16.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(1.dp)
                                    )
                            )
                        }
                        
                        // Destination Point
                        Text(
                            text = "DESTINATION",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showDestDropdown = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("est_dest_btn"),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.LocationOn,
                                            contentDescription = "Drop icon",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(tempDest.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = "Dropdown", modifier = Modifier.size(18.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = showDestDropdown,
                                onDismissRequest = { showDestDropdown = false }
                            ) {
                                landmarks.forEach { landmark ->
                                    DropdownMenuItem(
                                        text = { Text(landmark.name, fontSize = 13.sp) },
                                        onClick = {
                                            tempDest = landmark
                                            showDestDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Validation / Distance result
                if (tempPickup == tempDest) {
                    Text(
                        text = Locales.t("error_different_locations", currentLanguage),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Map,
                                contentDescription = "Route Distance",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Estimated Route Distance: ",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = String.format("%.2f km", distance),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Vehicle List Options with formulas
                    Text(
                        text = "CHOOSE VEHICLE TYPE TO CALCULATE DETAILS",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    VehicleType.entries.forEach { vehicle ->
                        val baseFare = vehicle.baseFare
                        val ratePerKm = vehicle.perKmRate
                        val vehicleFare = baseFare + (distance * ratePerKm)
                        val isSelected = selectedVehicle == vehicle
                        
                        Card(
                            onClick = { selectedVehicle = vehicle },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("est_vehicle_card_${vehicle.name}"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.05f),
                                                    shape = RoundedCornerShape(8.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = when (vehicle) {
                                                    VehicleType.BIKE -> Icons.Filled.DirectionsBike
                                                    VehicleType.AUTO -> Icons.Filled.LocalTaxi // closest to auto
                                                    VehicleType.CAR -> Icons.Filled.DirectionsCar
                                                },
                                                contentDescription = vehicle.displayName,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = vehicle.displayName,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onBackground
                                                )
                                                // Badges/Tags
                                                val (tagText, tagColor) = when (vehicle) {
                                                    VehicleType.BIKE -> Pair(Locales.t("fastest", currentLanguage), MaterialTheme.colorScheme.primary)
                                                    VehicleType.AUTO -> Pair(Locales.t("eco_friendly", currentLanguage), MaterialTheme.colorScheme.secondary)
                                                    VehicleType.CAR -> Pair("AC Cabin", MaterialTheme.colorScheme.tertiary)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .background(tagColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = tagText,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = tagColor
                                                    )
                                                }
                                            }
                                            Text(
                                                text = String.format("Base: ₹%.0f + ₹%.0f/km", baseFare, ratePerKm),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                                    Text(
                                        text = String.format("₹%.0f", vehicleFare),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                
                                if (isSelected) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    
                                    // Detailed Breakdown Row inside Selected Vehicle
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Base Fare", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                            Text(String.format("₹%.0f", baseFare), fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(String.format("Distance Charge (%.2f km × ₹%.0f/km)", distance, ratePerKm), fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                            Text(String.format("₹%.1f", distance * ratePerKm), fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Surge Multiplier (1.0x)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                            Text("₹0.00", fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Total Estimated Fare", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text(String.format("₹%.0f", vehicleFare), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    // Book This Ride CTA Button
                    Button(
                        onClick = {
                            onBookRide(tempPickup, tempDest, selectedVehicle)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("est_book_ride_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(imageVector = Icons.Filled.Check, contentDescription = "Check")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${Locales.t("book_now_btn", currentLanguage)} (${selectedVehicle.displayName})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
