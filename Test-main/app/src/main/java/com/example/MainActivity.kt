package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ShoppingCartCheckout
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.PosOrder
import com.example.data.PosRepository
import com.example.data.Product
import com.example.data.UiState
import com.example.data.local.LocalInventoryDatabase
import com.example.data.local.LocalInventoryRepository
import com.example.ui.LocalInventoryViewModel
import com.example.ui.PosViewModel
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.CompletedReceiptDialog
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LocalInventoryScreen
import com.example.ui.screens.OrderDetailDialog
import com.example.ui.screens.PaymentCheckoutSheet
import com.example.ui.screens.ProductEditorDialog
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.StoreSettingsDialog
import com.example.ui.theme.LedgerPOSTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

const val ROUTE_REGISTER = "register"
const val ROUTE_CHECKOUT = "checkout"
const val ROUTE_INVENTORY = "inventory"
const val ROUTE_SALES = "sales"
const val ROUTE_LOCAL_INVENTORY = "local_inventory"

private data class PosDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val POS_DESTINATIONS = listOf(
    PosDestination(
        route = ROUTE_REGISTER,
        labelRes = R.string.nav_register,
        selectedIcon = Icons.Rounded.PointOfSale,
        unselectedIcon = Icons.Outlined.PointOfSale
    ),
    PosDestination(
        route = ROUTE_CHECKOUT,
        labelRes = R.string.nav_checkout,
        selectedIcon = Icons.Rounded.ShoppingCartCheckout,
        unselectedIcon = Icons.Outlined.ShoppingCartCheckout
    ),
    PosDestination(
        route = ROUTE_INVENTORY,
        labelRes = R.string.nav_inventory,
        selectedIcon = Icons.Rounded.Inventory2,
        unselectedIcon = Icons.Outlined.Inventory2
    ),
    PosDestination(
        route = ROUTE_SALES,
        labelRes = R.string.nav_sales,
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    PosDestination(
        route = ROUTE_LOCAL_INVENTORY,
        labelRes = R.string.nav_local_inventory,
        selectedIcon = Icons.Rounded.Storage,
        unselectedIcon = Icons.Outlined.Storage
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LedgerPOSTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            LedgerPosShell(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerPosShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PosViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val localRepo = LocalInventoryRepository(
                    LocalInventoryDatabase.getInstance(app).localInventoryDao()
                )
                PosViewModel(PosRepository(db), currentUserId, localRepo)
            }
        }
    )

    val localInventoryViewModel: LocalInventoryViewModel = viewModel(
        key = "local_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val posRepository = PosRepository(db)
                val localRepo = LocalInventoryRepository(
                    LocalInventoryDatabase.getInstance(app).localInventoryDao()
                )
                LocalInventoryViewModel(
                    repository = localRepo,
                    onSyncToCloud = { item ->
                        posRepository.upsertProduct(
                            userId = currentUserId,
                            productId = item.cloudId,
                            name = item.productName,
                            sku = item.sku,
                            category = item.category,
                            priceCents = item.priceCents,
                            costCents = item.priceCents / 3L,
                            stockQuantity = item.currentStockLevel.toLong(),
                            lowStockThreshold = item.lowStockThreshold.toLong(),
                            active = true,
                            barcode = null
                        )
                    }
                )
            }
        }
    )

    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val dailySalesRevenueState by viewModel.dailySalesRevenueState.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val cartSummary by viewModel.cartSummary.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val completedReceipt by viewModel.completedReceipt.collectAsStateWithLifecycle()
    val selectedOrderLineItems by viewModel.selectedOrderLineItems.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var showCheckoutSheet by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductEditor by remember { mutableStateOf(false) }
    var inspectingOrder by remember { mutableStateOf<PosOrder?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val lowStockAlertCount = remember(productsState) {
        val list = (productsState as? UiState.Success)?.data ?: emptyList()
        list.count { it.active && (it.isLowStock || it.isOutOfStock) }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_REGISTER

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                            )
                            Column {
                                Text(
                                    text = storeSettings.storeName,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "LIVE SYNC • TAX ${String.format(Locale.US, "%.2f%%", storeSettings.taxRateBps / 100.0)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("store_settings_button")
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.cd_store_settings)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        POS_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    val badgeCount = when (dest.route) {
                                        ROUTE_CHECKOUT -> cartSummary.itemCount
                                        ROUTE_INVENTORY -> lowStockAlertCount
                                        else -> 0
                                    }
                                    if (badgeCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(badgeCount.toString()) } }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = null
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        POS_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    val badgeCount = when (dest.route) {
                                        ROUTE_CHECKOUT -> cartSummary.itemCount
                                        ROUTE_INVENTORY -> lowStockAlertCount
                                        else -> 0
                                    }
                                    if (badgeCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(badgeCount.toString()) } }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = null
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_REGISTER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_REGISTER) {
                        RegisterScreen(
                            productsState = productsState,
                            cartSummary = cartSummary,
                            isProcessing = isProcessing,
                            onAddToCart = viewModel::addToCart,
                            onUpdateCartQuantity = viewModel::updateCartQuantity,
                            onClearCart = viewModel::clearCart,
                            onOpenCheckoutSheet = { showCheckoutSheet = true },
                            onOpenAddProduct = {
                                editingProduct = null
                                showProductEditor = true
                            },
                            onSeedStarterCatalog = viewModel::seedStarterCatalog
                        )
                    }

                    composable(ROUTE_CHECKOUT) {
                        CheckoutScreen(
                            productsState = productsState,
                            cartSummary = cartSummary,
                            isProcessing = isProcessing,
                            onAddToCart = viewModel::addToCart,
                            onUpdateCartQuantity = viewModel::updateCartQuantity,
                            onSetDiscountCents = viewModel::setDiscountCents,
                            onClearCart = viewModel::clearCart,
                            onFinalizeSale = { method, tendered, note ->
                                viewModel.processPayment(method, tendered, note)
                            },
                            onSeedStarterCatalog = viewModel::seedStarterCatalog,
                            onOpenAddProduct = {
                                editingProduct = null
                                showProductEditor = true
                            }
                        )
                    }

                    composable(ROUTE_INVENTORY) {
                        InventoryScreen(
                            productsState = productsState,
                            isProcessing = isProcessing,
                            onAdjustStock = viewModel::adjustProductStock,
                            onOpenProductEditor = { product ->
                                editingProduct = product
                                showProductEditor = true
                            },
                            onSeedStarterCatalog = viewModel::seedStarterCatalog,
                            cartSummary = cartSummary,
                            onAddToCart = viewModel::addToCart,
                            onUpdateCartQuantity = viewModel::updateCartQuantity,
                            onClearCart = viewModel::clearCart,
                            onOpenCheckout = { navigateTo(ROUTE_CHECKOUT) }
                        )
                    }

                    composable(ROUTE_SALES) {
                        SalesScreen(
                            ordersState = ordersState,
                            dailyRevenueState = dailySalesRevenueState,
                            onSelectOrder = { order ->
                                inspectingOrder = order
                                viewModel.loadOrderLineItems(order.id)
                            }
                        )
                    }

                    composable(ROUTE_LOCAL_INVENTORY) {
                        LocalInventoryScreen(viewModel = localInventoryViewModel)
                    }
                }
            }
        }
    }

    if (showCheckoutSheet) {
        PaymentCheckoutSheet(
            cartSummary = cartSummary,
            isProcessing = isProcessing,
            onUpdateCartQuantity = viewModel::updateCartQuantity,
            onSetDiscountCents = viewModel::setDiscountCents,
            onClearCart = viewModel::clearCart,
            onProcessPayment = { method, tendered, note ->
                viewModel.processPayment(method, tendered, note) {
                    showCheckoutSheet = false
                }
            },
            onDismiss = { showCheckoutSheet = false }
        )
    }

    completedReceipt?.let { receipt ->
        CompletedReceiptDialog(
            receipt = receipt,
            storeName = storeSettings.storeName,
            onDismiss = viewModel::dismissCompletedReceipt
        )
    }

    if (showProductEditor) {
        ProductEditorDialog(
            initialProduct = editingProduct,
            isProcessing = isProcessing,
            onSave = { id, name, sku, category, priceCents, costCents, stockQty, threshold, active, barcode ->
                viewModel.saveProduct(
                    productId = id,
                    name = name,
                    sku = sku,
                    category = category,
                    priceCents = priceCents,
                    costCents = costCents,
                    stockQuantity = stockQty,
                    lowStockThreshold = threshold,
                    active = active,
                    barcode = barcode
                ) {
                    showProductEditor = false
                }
            },
            onDelete = if (editingProduct != null) {
                { productId ->
                    viewModel.deleteProduct(productId) {
                        showProductEditor = false
                    }
                }
            } else {
                null
            },
            onDismiss = { showProductEditor = false }
        )
    }

    inspectingOrder?.let { order ->
        OrderDetailDialog(
            order = order,
            lineItems = selectedOrderLineItems,
            isProcessing = isProcessing,
            onRefundOrder = { orderId, reason ->
                viewModel.refundOrder(orderId, reason) {
                    inspectingOrder = null
                }
            },
            onDismiss = { inspectingOrder = null }
        )
    }

    if (showSettingsDialog) {
        StoreSettingsDialog(
            storeSettings = storeSettings,
            userEmail = userEmail,
            isProcessing = isProcessing,
            onSaveSettings = { name, taxBps ->
                viewModel.saveStoreSettings(name, taxBps) {
                    showSettingsDialog = false
                }
            },
            onSignOut = {
                showSettingsDialog = false
                signOut(credentialManager, scope)
            },
            onDismiss = { showSettingsDialog = false }
        )
    }
}
