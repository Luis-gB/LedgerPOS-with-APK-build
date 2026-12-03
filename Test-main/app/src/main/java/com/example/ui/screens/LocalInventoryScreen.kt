package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.formatCents
import com.example.data.local.LocalInventoryEntity
import com.example.ui.LocalInventoryViewModel
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun LocalInventoryScreen(
    viewModel: LocalInventoryViewModel,
    modifier: Modifier = Modifier
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val alertThreshold by viewModel.alertThreshold.collectAsStateWithLifecycle()
    val cartState by viewModel.cartState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncMessage by viewModel.syncMessage.collectAsStateWithLifecycle()

    LocalInventoryScreenContent(
        products = products,
        onAddProduct = { name, sku, priceCents, stock ->
            viewModel.addProduct(
                productName = name,
                sku = sku,
                priceCents = priceCents,
                currentStockLevel = stock
            )
        },
        onAdjustStock = viewModel::adjustStock,
        onDeleteProduct = viewModel::deleteProduct,
        modifier = modifier,
        isSyncing = isSyncing,
        syncMessage = syncMessage,
        onSyncPending = viewModel::syncUnsyncedToCloud,
        onClearSyncMessage = viewModel::clearSyncMessage,
        alertThreshold = alertThreshold,
        onAlertThresholdChange = viewModel::setAlertThreshold,
        onAddProductWithThreshold = { name, sku, priceCents, stock, threshold ->
            viewModel.addProduct(
                productName = name,
                sku = sku,
                priceCents = priceCents,
                currentStockLevel = stock,
                lowStockThreshold = threshold
            )
        },
        cartState = cartState,
        onAddToCart = viewModel::addToCart,
        onUpdateCartQuantity = viewModel::updateCartQuantity,
        onClearCart = viewModel::clearCart,
        onCompleteCheckout = viewModel::completeLocalCheckout,
        onUpdateProduct = viewModel::updateProduct
    )
}

@Composable
fun LocalInventoryScreenContent(
    products: List<LocalInventoryEntity>,
    onAddProduct: (name: String, sku: String, priceCents: Long, stockLevel: Int) -> Unit,
    onAdjustStock: (Long, Int) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isSyncing: Boolean = false,
    syncMessage: String? = null,
    onSyncPending: (() -> Unit)? = null,
    onClearSyncMessage: (() -> Unit)? = null,
    alertThreshold: Int? = null,
    onAlertThresholdChange: ((Int) -> Unit)? = null,
    onAddProductWithThreshold: ((name: String, sku: String, priceCents: Long, stockLevel: Int, threshold: Int) -> Unit)? = null,
    cartState: SalesCartState? = null,
    onAddToCart: ((LocalInventoryEntity) -> Unit)? = null,
    onUpdateCartQuantity: ((Long, Int, Int) -> Unit)? = null,
    onClearCart: (() -> Unit)? = null,
    onCompleteCheckout: (() -> Unit)? = null,
    onUpdateProduct: ((existing: LocalInventoryEntity, name: String, sku: String, priceCents: Long, stockLevel: Int, threshold: Int) -> Unit)? = null
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingLocalItem by remember { mutableStateOf<LocalInventoryEntity?>(null) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showLowStockOnly by rememberSaveable { mutableStateOf(false) }
    var localAlertThreshold by rememberSaveable { mutableIntStateOf(5) }
    var fallbackCartQty by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var fallbackCheckoutMessage by remember { mutableStateOf<String?>(null) }

    val effectiveThreshold = (alertThreshold ?: localAlertThreshold).coerceAtLeast(1)
    val updateThreshold: (Int) -> Unit = { newValue ->
        val clamped = newValue.coerceIn(1, 10_000)
        localAlertThreshold = clamped
        onAlertThresholdChange?.invoke(clamped)
    }

    val effectiveCartState = remember(cartState, products, fallbackCartQty) {
        if (cartState != null) {
            cartState
        } else {
            val byId = products.associateBy { it.id }
            val lines = fallbackCartQty.entries.mapNotNull { (id, qty) ->
                val entity = byId[id] ?: return@mapNotNull null
                val clamped = qty.coerceAtMost(entity.currentStockLevel)
                if (clamped <= 0) {
                    null
                } else {
                    SalesCartLine(
                        id = entity.id.toString(),
                        name = entity.productName,
                        sku = entity.sku,
                        unitPriceCents = entity.priceCents,
                        quantity = clamped,
                        maxStock = entity.currentStockLevel
                    )
                }
            }
            val subtotal = lines.sumOf { it.lineTotalCents }
            val taxRateBps = 825L
            val tax = ((subtotal * taxRateBps) / 10_000.0).roundToLong()
            SalesCartState(
                lines = lines,
                subtotalCents = subtotal,
                discountCents = 0L,
                taxCents = tax,
                totalCents = subtotal + tax,
                itemCount = lines.sumOf { it.quantity },
                taxRateBps = taxRateBps
            )
        }
    }
    val inCartById = remember(effectiveCartState.lines) {
        effectiveCartState.lines.associate { (it.id.toLongOrNull() ?: -1L) to it.quantity }
    }
    val stockById = remember(products) { products.associate { it.id to it.currentStockLevel } }

    val handleAddToCart: (LocalInventoryEntity) -> Unit = { entity ->
        if (onAddToCart != null) {
            onAddToCart(entity)
        } else if (entity.currentStockLevel > 0) {
            val current = fallbackCartQty[entity.id] ?: 0
            if (current + 1 <= entity.currentStockLevel) {
                fallbackCartQty = fallbackCartQty + (entity.id to (current + 1))
            }
        }
    }
    val handleUpdateCartQty: (String, Int) -> Unit = { idStr, newQty ->
        val idLong = idStr.toLongOrNull()
        if (idLong != null) {
            val maxStock = stockById[idLong] ?: 0
            if (onUpdateCartQuantity != null) {
                onUpdateCartQuantity(idLong, newQty, maxStock)
            } else if (newQty <= 0) {
                fallbackCartQty = fallbackCartQty - idLong
            } else {
                val clamped = newQty.coerceAtMost(maxStock.coerceAtLeast(0))
                fallbackCartQty = if (clamped <= 0) {
                    fallbackCartQty - idLong
                } else {
                    fallbackCartQty + (idLong to clamped)
                }
            }
        }
    }
    val handleClearCart: () -> Unit = {
        if (onClearCart != null) {
            onClearCart()
        } else {
            fallbackCartQty = emptyMap()
        }
    }
    val handleCheckout: () -> Unit = {
        if (onCompleteCheckout != null) {
            onCompleteCheckout()
        } else {
            val total = effectiveCartState.totalCents
            val count = effectiveCartState.itemCount
            effectiveCartState.lines.forEach { line ->
                line.id.toLongOrNull()?.let { idLong ->
                    onAdjustStock(idLong, -line.quantity)
                }
            }
            fallbackCartQty = emptyMap()
            fallbackCheckoutMessage = "Checked out $count item(s) • ${formatCents(total)}"
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val unsyncedCount = remember(products) { products.count { !it.synced } }
    val belowThresholdProducts = remember(products, effectiveThreshold) {
        products.filter { it.currentStockLevel < effectiveThreshold }
    }
    val outOfStockCount = remember(belowThresholdProducts) {
        belowThresholdProducts.count { it.currentStockLevel <= 0 }
    }

    val filteredProducts = remember(products, searchQuery, showLowStockOnly, effectiveThreshold) {
        val q = searchQuery.trim()
        products.filter { item ->
            val matchesSearch = q.isEmpty() ||
                item.productName.contains(q, ignoreCase = true) ||
                item.sku.contains(q, ignoreCase = true)
            val matchesStockFilter = !showLowStockOnly || item.currentStockLevel < effectiveThreshold
            matchesSearch && matchesStockFilter
        }
    }

    val activeSnackbarMessage = syncMessage ?: fallbackCheckoutMessage
    LaunchedEffect(activeSnackbarMessage) {
        if (activeSnackbarMessage != null) {
            snackbarHostState.showSnackbar(activeSnackbarMessage)
            onClearSyncMessage?.invoke()
            fallbackCheckoutMessage = null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 760.dp

        Row(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!isWideScreen && effectiveCartState.lines.isNotEmpty()) {
                        SalesCartPanel(
                            cartState = effectiveCartState,
                            onUpdateQuantity = handleUpdateCartQty,
                            onClearCart = handleClearCart,
                            onCheckout = handleCheckout,
                            checkoutLabel = "Checkout",
                            isWidePanel = false
                        )
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { showAddDialog = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("local_add_product_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add local product"
                        )
                    }
                }
            ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search products by name or SKU…") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.cd_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp)
                    .testTag("local_inventory_search_input")
            )

            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Room Inventory",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "On-device SQLite catalog (${products.size} items)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${products.sumOf { it.currentStockLevel }} units",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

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
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Low-stock alert below:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { updateThreshold(effectiveThreshold - 1) },
                                enabled = effectiveThreshold > 1,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_threshold_decrease")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease alert threshold")
                            }
                            Surface(
                                onClick = { showThresholdDialog = true },
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("local_threshold_value")
                            ) {
                                Text(
                                    text = "< $effectiveThreshold",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { updateThreshold(effectiveThreshold + 1) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_threshold_increase")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase alert threshold")
                            }
                        }
                    }

                    if (unsyncedCount > 0 && onSyncPending != null) {
                        Button(
                            onClick = onSyncPending,
                            enabled = !isSyncing,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("local_sync_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Syncing to Live Register…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Sync to Register ($unsyncedCount)")
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = belowThresholdProducts.isNotEmpty()) {
                val hasOutOfStock = outOfStockCount > 0
                Surface(
                    color = if (hasOutOfStock) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (hasOutOfStock) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (hasOutOfStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                        .testTag("local_low_stock_notification")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "${belowThresholdProducts.size} product(s) below threshold (< $effectiveThreshold)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (hasOutOfStock) {
                                    Text(
                                        text = "$outOfStockCount out of stock — restock needed",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        FilterChip(
                            selected = showLowStockOnly,
                            onClick = { showLowStockOnly = !showLowStockOnly },
                            label = { Text(if (showLowStockOnly) "All" else "Low Only") },
                            modifier = Modifier.testTag("local_low_stock_filter_chip")
                        )
                    }
                }
            }

            if (products.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "No local products yet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Tap the + button below to store a product in Room.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (filteredProducts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No matching products found",
                            style = MaterialTheme.typography.titleMedium
                        )
                        TextButton(onClick = {
                            searchQuery = ""
                            showLowStockOnly = false
                        }) {
                            Text("Clear filters")
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("local_inventory_list")
                ) {
                    items(filteredProducts, key = { it.id }) { item ->
                        LocalProductCard(
                            item = item,
                            alertThreshold = effectiveThreshold,
                            inCartQty = inCartById[item.id] ?: 0,
                            onAddToCart = { handleAddToCart(item) },
                            onAdjustStock = { delta -> onAdjustStock(item.id, delta) },
                            onEdit = if (onUpdateProduct != null) {
                                { editingLocalItem = item }
                            } else {
                                null
                            },
                            onDelete = { onDeleteProduct(item.id) }
                        )
                    }
                }
            }
        }
    }

            if (isWideScreen) {
                SalesCartPanel(
                    cartState = effectiveCartState,
                    onUpdateQuantity = handleUpdateCartQty,
                    onClearCart = handleClearCart,
                    onCheckout = handleCheckout,
                    checkoutLabel = "Checkout",
                    isWidePanel = true
                )
            }
        }
    }

    if (showAddDialog || editingLocalItem != null) {
        val currentEditing = editingLocalItem
        AddLocalProductDialog(
            initialItem = currentEditing,
            defaultThreshold = effectiveThreshold,
            onSave = { name, sku, priceCents, stockLevel, threshold ->
                if (currentEditing != null && onUpdateProduct != null) {
                    onUpdateProduct(currentEditing, name, sku, priceCents, stockLevel, threshold)
                } else if (onAddProductWithThreshold != null) {
                    onAddProductWithThreshold(name, sku, priceCents, stockLevel, threshold)
                } else {
                    onAddProduct(name, sku, priceCents, stockLevel)
                }
                showAddDialog = false
                editingLocalItem = null
            },
            onDismiss = {
                showAddDialog = false
                editingLocalItem = null
            }
        )
    }

    if (showThresholdDialog) {
        ThresholdEditorDialog(
            currentThreshold = effectiveThreshold,
            onSave = { newVal ->
                updateThreshold(newVal)
                showThresholdDialog = false
            },
            onDismiss = { showThresholdDialog = false }
        )
    }
}

@Composable
private fun LocalProductCard(
    item: LocalInventoryEntity,
    alertThreshold: Int,
    inCartQty: Int,
    onAddToCart: () -> Unit,
    onAdjustStock: (Int) -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val isOut = item.currentStockLevel <= 0
    val isLow = item.currentStockLevel in 1 until alertThreshold

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isOut -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                isLow -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isOut || isLow) 1.5.dp else 1.dp,
            color = when {
                isOut -> MaterialTheme.colorScheme.error
                isLow -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_product_card_${item.sku}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.sku,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isOut || isLow) {
                            Surface(
                                color = if (isOut) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("local_low_stock_indicator_${item.sku}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = if (isOut) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                    Text(
                                        text = if (isOut) "Out of Stock" else "Low Stock (< $alertThreshold)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOut) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                            }
                        }
                        if (!item.synced) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("local_only_badge_${item.sku}")
                            ) {
                                Text(
                                    text = "Local Only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = formatCents(item.priceCents),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onAdjustStock(-1) },
                        enabled = item.currentStockLevel > 0,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease stock")
                    }

                    Surface(
                        color = when {
                            isOut -> MaterialTheme.colorScheme.errorContainer
                            isLow -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${item.currentStockLevel} in stock",
                            style = MaterialTheme.typography.labelLarge,
                            color = when {
                                isOut -> MaterialTheme.colorScheme.onErrorContainer
                                isLow -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = { onAdjustStock(1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase stock")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEdit != null) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_edit_product_${item.sku}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit ${item.productName}"
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${item.productName}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            val canAdd = item.currentStockLevel > 0 && inCartQty < item.currentStockLevel
            FilledTonalButton(
                onClick = onAddToCart,
                enabled = canAdd,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("local_add_to_cart_${item.sku}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddShoppingCart,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isOut -> "Out of Stock"
                        inCartQty > 0 -> "Add to Cart ($inCartQty)"
                        else -> "Add to Cart"
                    }
                )
            }
        }
    }
}

@Composable
private fun AddLocalProductDialog(
    initialItem: LocalInventoryEntity? = null,
    defaultThreshold: Int,
    onSave: (name: String, sku: String, priceCents: Long, stockLevel: Int, threshold: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.productName ?: "") }
    var sku by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.sku ?: "") }
    var priceText by rememberSaveable(initialItem?.id) {
        mutableStateOf(
            if (initialItem != null) String.format(Locale.US, "%.2f", initialItem.priceCents / 100.0) else ""
        )
    }
    var stockText by rememberSaveable(initialItem?.id) {
        mutableStateOf((initialItem?.currentStockLevel ?: 10).toString())
    }
    var thresholdText by rememberSaveable(initialItem?.id) {
        mutableStateOf((initialItem?.lowStockThreshold ?: defaultThreshold).toString())
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialItem == null) "Add Product to Room" else "Edit Local Product") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name*") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_name_input")
                )
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it },
                    label = { Text("SKU*") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_sku_input")
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Price ($)*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_price_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Stock Level*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("local_product_stock_input")
                    )
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it },
                        label = { Text("Low Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("local_product_threshold_input")
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanSku = sku.trim().uppercase()
                    val price = priceText.toDoubleOrNull()
                    val stock = stockText.toIntOrNull()
                    val threshold = thresholdText.toIntOrNull() ?: defaultThreshold
                    when {
                        cleanName.isEmpty() -> errorText = "Enter a product name."
                        cleanSku.isEmpty() -> errorText = "Enter a SKU."
                        price == null || price < 0.0 -> errorText = "Enter a valid price."
                        stock == null || stock < 0 -> errorText = "Enter a valid stock level."
                        threshold < 1 -> errorText = "Threshold must be at least 1."
                        else -> onSave(cleanName, cleanSku, (price * 100.0).roundToLong(), stock, threshold)
                    }
                },
                modifier = Modifier.testTag("local_save_product_button")
            ) {
                Text(if (initialItem == null) "Add Item" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ThresholdEditorDialog(
    currentThreshold: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var thresholdText by rememberSaveable(currentThreshold) {
        mutableStateOf(currentThreshold.toString())
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stock Alert Threshold") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Highlight products when stock drops below this unit count.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text("Minimum Stock Threshold") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_threshold_dialog_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = thresholdText.trim().toIntOrNull()
                    if (parsed == null || parsed < 1) {
                        errorText = "Enter a number of 1 or more."
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.testTag("local_threshold_save_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
