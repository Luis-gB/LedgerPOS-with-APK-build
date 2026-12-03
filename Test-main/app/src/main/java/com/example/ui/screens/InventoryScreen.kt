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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Clear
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.R
import com.example.data.Product
import com.example.data.UiState
import com.example.data.formatCents
import com.example.ui.CartSummary
import java.util.Locale
import kotlin.math.roundToLong

private enum class InventoryFilter(val label: String) {
    ALL("All"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock"),
    ARCHIVED("Archived")
}

@Composable
fun InventoryScreen(
    productsState: UiState<List<Product>>,
    isProcessing: Boolean,
    onAdjustStock: (String, Long) -> Unit,
    onOpenProductEditor: (Product?) -> Unit,
    onSeedStarterCatalog: () -> Unit,
    modifier: Modifier = Modifier,
    cartSummary: CartSummary = CartSummary(),
    onAddToCart: ((Product) -> Unit)? = null,
    onUpdateCartQuantity: ((String, Int, Long) -> Unit)? = null,
    onClearCart: (() -> Unit)? = null,
    onOpenCheckout: (() -> Unit)? = null
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(InventoryFilter.ALL) }
    var customThresholdOverride by rememberSaveable { mutableStateOf<Int?>(null) }
    var showThresholdDialog by remember { mutableStateOf(false) }

    val products = remember(productsState) {
        (productsState as? UiState.Success)?.data ?: emptyList()
    }

    val cartQtyByProductId = remember(cartSummary.items) {
        cartSummary.items.associate { it.product.id to it.quantity }
    }
    val stockByProductId = remember(products) {
        products.associate { it.id to it.stockQuantity }
    }
    val salesCartState = remember(cartSummary) { cartSummary.toSalesCartState() }

    val isProductLow: (Product) -> Boolean = remember(customThresholdOverride) {
        { product ->
            val override = customThresholdOverride
            if (override != null) {
                product.stockQuantity in 1L until override.toLong()
            } else {
                product.isLowStock
            }
        }
    }

    val filteredProducts = remember(products, searchQuery, activeFilter, customThresholdOverride) {
        products.filter { product ->
            val matchesFilter = when (activeFilter) {
                InventoryFilter.ALL -> product.active
                InventoryFilter.LOW_STOCK -> product.active && isProductLow(product)
                InventoryFilter.OUT_OF_STOCK -> product.active && product.isOutOfStock
                InventoryFilter.ARCHIVED -> !product.active
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                product.name.contains(q, ignoreCase = true) ||
                product.sku.contains(q, ignoreCase = true) ||
                product.category.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val totalUnits = remember(products) { products.filter { it.active }.sumOf { it.stockQuantity } }
    val lowStockCount = remember(products, customThresholdOverride) {
        products.count { it.active && isProductLow(it) }
    }
    val outOfStockCount = remember(products) { products.count { it.active && it.isOutOfStock } }
    val alertCount = lowStockCount + outOfStockCount
    val showCartUi = onAddToCart != null && onUpdateCartQuantity != null && onClearCart != null && onOpenCheckout != null

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 760.dp

        Row(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!isWideScreen && showCartUi && salesCartState.lines.isNotEmpty()) {
                        SalesCartPanel(
                            cartState = salesCartState,
                            onUpdateQuantity = { id, newQty ->
                                onUpdateCartQuantity(id, newQty, stockByProductId[id] ?: 0L)
                            },
                            onClearCart = onClearCart,
                            onCheckout = onOpenCheckout,
                            checkoutLabel = "Checkout",
                            isWidePanel = false
                        )
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { onOpenProductEditor(null) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_product_fab")
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_add_product)
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
            // Inventory KPI Summary Cards
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InventoryKpiCard(
                    label = "Active SKUs",
                    value = products.count { it.active }.toString(),
                    subValue = "$totalUnits units",
                    modifier = Modifier.weight(1f)
                )
                InventoryKpiCard(
                    label = "Low Stock",
                    value = lowStockCount.toString(),
                    subValue = customThresholdOverride?.let { "Below < $it" } ?: "Alert ≤ item min",
                    highlightAmber = lowStockCount > 0,
                    modifier = Modifier.weight(1f)
                )
                InventoryKpiCard(
                    label = "Out of Stock",
                    value = outOfStockCount.toString(),
                    subValue = "Needs restock",
                    highlightError = outOfStockCount > 0,
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(visible = alertCount > 0) {
                val hasOut = outOfStockCount > 0
                Surface(
                    color = if (hasOut) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (hasOut) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (hasOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                        .testTag("inventory_low_stock_notification")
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
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$alertCount item(s) need restock" +
                                    (customThresholdOverride?.let { " (< $it units)" } ?: " (below threshold)"),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        TextButton(
                            onClick = {
                                activeFilter = if (lowStockCount > 0) {
                                    InventoryFilter.LOW_STOCK
                                } else {
                                    InventoryFilter.OUT_OF_STOCK
                                }
                            }
                        ) {
                            Text("Review")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter inventory by name, SKU, or category…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Rounded.Clear,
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
                    .padding(horizontal = 16.dp)
                    .testTag("inventory_search_input")
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(InventoryFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
                item {
                    FilterChip(
                        selected = customThresholdOverride != null,
                        onClick = { showThresholdDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                customThresholdOverride?.let { "Alert < $it" } ?: "Set Threshold"
                            )
                        },
                        modifier = Modifier.testTag("inventory_threshold_chip")
                    )
                }
            }

            when (productsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = productsState.message,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                is UiState.Success -> {
                    if (products.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("No inventory items yet", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Tap + to create a product or load starter items.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onSeedStarterCatalog,
                                    enabled = !isProcessing
                                ) {
                                    Text(stringResource(R.string.action_load_starter_catalog))
                                }
                            }
                        }
                    } else if (filteredProducts.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No items in ${activeFilter.label}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                .testTag("inventory_list")
                        ) {
                            items(filteredProducts, key = { it.id }) { product ->
                                InventoryItemCard(
                                    product = product,
                                    customThresholdOverride = customThresholdOverride,
                                    inCartQty = cartQtyByProductId[product.id] ?: 0,
                                    onAddToCart = if (onAddToCart != null) {
                                        { onAddToCart(product) }
                                    } else {
                                        null
                                    },
                                    onAdjustStock = { delta -> onAdjustStock(product.id, delta) },
                                    onEdit = { onOpenProductEditor(product) }
                                )
                            }
                        }
                    }
                }
            }
                }
            }

            if (isWideScreen && showCartUi) {
                SalesCartPanel(
                    cartState = salesCartState,
                    onUpdateQuantity = { id, newQty ->
                        onUpdateCartQuantity(id, newQty, stockByProductId[id] ?: 0L)
                    },
                    onClearCart = onClearCart,
                    onCheckout = onOpenCheckout,
                    checkoutLabel = "Checkout",
                    isWidePanel = true
                )
            }
        }
    }

    if (showThresholdDialog) {
        var thresholdInput by rememberSaveable(customThresholdOverride) {
            mutableStateOf((customThresholdOverride ?: 5).toString())
        }
        AlertDialog(
            onDismissRequest = { showThresholdDialog = false },
            title = { Text("Alert Threshold Override") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Highlight active products below this stock count, or reset to use each item's own threshold.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = thresholdInput,
                        onValueChange = { thresholdInput = it },
                        label = { Text("Highlight stock below") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inventory_threshold_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = thresholdInput.trim().toIntOrNull()
                        if (parsed != null && parsed >= 1) {
                            customThresholdOverride = parsed.coerceIn(1, 10_000)
                        }
                        showThresholdDialog = false
                    },
                    modifier = Modifier.testTag("inventory_threshold_save_button")
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        customThresholdOverride = null
                        showThresholdDialog = false
                    }
                ) {
                    Text("Use Item Defaults")
                }
            }
        )
    }
}

@Composable
private fun InventoryKpiCard(
    label: String,
    value: String,
    subValue: String,
    highlightAmber: Boolean = false,
    highlightError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        highlightError -> MaterialTheme.colorScheme.errorContainer
        highlightAmber -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        highlightError -> MaterialTheme.colorScheme.onErrorContainer
        highlightAmber -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InventoryItemCard(
    product: Product,
    customThresholdOverride: Int?,
    inCartQty: Int,
    onAddToCart: (() -> Unit)?,
    onAdjustStock: (Long) -> Unit,
    onEdit: () -> Unit
) {
    val isOut = product.isOutOfStock
    val isLow = if (customThresholdOverride != null) {
        product.stockQuantity in 1L until customThresholdOverride.toLong()
    } else {
        product.isLowStock
    }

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
            .testTag("inventory_card_${product.sku}")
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
                                text = product.sku,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                                modifier = Modifier.testTag("inventory_low_stock_indicator_${product.sku}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
                                        text = when {
                                            isOut -> "Out of Stock"
                                            customThresholdOverride != null -> "Low (< $customThresholdOverride)"
                                            else -> "Low (≤ ${product.lowStockThreshold})"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOut) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = product.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCents(product.priceCents),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Cost ${formatCents(product.costCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quick Stock Stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onAdjustStock(-1L) },
                        enabled = product.stockQuantity > 0L,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease stock by 1")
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
                            text = "${product.stockQuantity} units",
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
                        onClick = { onAdjustStock(1L) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase stock by 1")
                    }

                    TextButton(
                        onClick = { onAdjustStock(5L) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("+5")
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${product.name}")
                }
            }

            if (onAddToCart != null) {
                val canAdd = product.active && !product.isOutOfStock && inCartQty < product.stockQuantity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                    FilledTonalButton(
                        onClick = onAddToCart,
                        enabled = canAdd,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("inventory_add_to_cart_${product.sku}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                product.isOutOfStock -> "Out of Stock"
                                inCartQty > 0 -> "Add to Cart ($inCartQty)"
                                else -> "Add to Cart"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProductEditorDialog(
    initialProduct: Product?,
    isProcessing: Boolean,
    onSave: (
        productId: String?,
        name: String,
        sku: String,
        category: String,
        priceCents: Long,
        costCents: Long,
        stockQuantity: Long,
        lowStockThreshold: Long,
        active: Boolean,
        barcode: String?
    ) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialProduct?.name ?: "") }
    var sku by rememberSaveable { mutableStateOf(initialProduct?.sku ?: "") }
    var category by rememberSaveable { mutableStateOf(initialProduct?.category ?: "General") }
    var priceText by rememberSaveable {
        mutableStateOf(
            if (initialProduct != null) String.format(Locale.US, "%.2f", initialProduct.priceCents / 100.0) else ""
        )
    }
    var costText by rememberSaveable {
        mutableStateOf(
            if (initialProduct != null) String.format(Locale.US, "%.2f", initialProduct.costCents / 100.0) else "0.00"
        )
    }
    var stockText by rememberSaveable {
        mutableStateOf(initialProduct?.stockQuantity?.toString() ?: "10")
    }
    var thresholdText by rememberSaveable {
        mutableStateOf(initialProduct?.lowStockThreshold?.toString() ?: "5")
    }
    var barcode by rememberSaveable { mutableStateOf(initialProduct?.barcode ?: "") }
    var active by rememberSaveable { mutableStateOf(initialProduct?.active ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (initialProduct == null) "New Product" else "Edit Product")
                if (initialProduct != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(initialProduct.id) },
                        enabled = !isProcessing,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete product",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Product Name*") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it.take(32) },
                        label = { Text("SKU*") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_sku_input")
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it.take(40) },
                        label = { Text("Category*") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Price ($)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_price_input")
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Cost ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Stock Qty*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_stock_input")
                    )
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it },
                        label = { Text("Low Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it.take(64) },
                    label = { Text("Barcode / UPC (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Visible on POS Register", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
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
                    val cleanCategory = category.trim()
                    val price = priceText.toDoubleOrNull()
                    val cost = costText.toDoubleOrNull() ?: 0.0
                    val stock = stockText.toLongOrNull()
                    val threshold = thresholdText.toLongOrNull() ?: 5L

                    when {
                        cleanName.isEmpty() -> validationError = "Enter a product name."
                        cleanSku.isEmpty() -> validationError = "Enter a SKU code."
                        cleanCategory.isEmpty() -> validationError = "Enter a category."
                        price == null || price < 0.0 -> validationError = "Enter a valid selling price."
                        cost < 0.0 -> validationError = "Cost cannot be negative."
                        stock == null || stock < 0L -> validationError = "Enter a valid stock count."
                        else -> {
                            validationError = null
                            onSave(
                                initialProduct?.id,
                                cleanName,
                                cleanSku,
                                cleanCategory,
                                (price * 100.0).roundToLong(),
                                (cost * 100.0).roundToLong(),
                                stock,
                                threshold.coerceIn(0L, 10_000L),
                                active,
                                barcode.trim().ifEmpty { null }
                            )
                        }
                    }
                },
                enabled = !isProcessing,
                modifier = Modifier.testTag("save_product_button")
            ) {
                Text(if (isProcessing) "Saving…" else "Save Product")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
