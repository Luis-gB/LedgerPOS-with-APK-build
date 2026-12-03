package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.data.PaymentMethod
import com.example.data.Product
import com.example.data.UiState
import com.example.data.formatCents
import com.example.ui.CartSummary
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun CheckoutScreen(
    productsState: UiState<List<Product>>,
    cartSummary: CartSummary,
    isProcessing: Boolean,
    onAddToCart: (Product) -> Unit,
    onUpdateCartQuantity: (String, Int, Long) -> Unit,
    onSetDiscountCents: (Long) -> Unit,
    onClearCart: () -> Unit,
    onFinalizeSale: (PaymentMethod, Long, String?) -> Unit,
    onSeedStarterCatalog: () -> Unit,
    onOpenAddProduct: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var compactTabIndex by rememberSaveable { mutableIntStateOf(0) }

    val activeProducts = remember(productsState) {
        (productsState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
    }
    val categories = remember(activeProducts) {
        listOf("All") + activeProducts.map { it.category }.distinct().sorted()
    }
    val filteredProducts = remember(activeProducts, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        activeProducts.filter { product ->
            val matchesCat = selectedCategory == "All" || product.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                product.name.contains(q, ignoreCase = true) ||
                product.sku.contains(q, ignoreCase = true) ||
                (product.barcode?.contains(q, ignoreCase = true) == true)
            matchesCat && matchesQuery
        }
    }
    val cartQtyByProductId = remember(cartSummary.items) {
        cartSummary.items.associate { it.product.id to it.quantity }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                CheckoutCatalogPane(
                    productsState = productsState,
                    activeProducts = activeProducts,
                    filteredProducts = filteredProducts,
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    cartQtyByProductId = cartQtyByProductId,
                    isProcessing = isProcessing,
                    onAddToCart = onAddToCart,
                    onSeedStarterCatalog = onSeedStarterCatalog,
                    onOpenAddProduct = onOpenAddProduct,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                VerticalDivider()
                CheckoutPaymentPane(
                    cartSummary = cartSummary,
                    isProcessing = isProcessing,
                    onUpdateCartQuantity = onUpdateCartQuantity,
                    onSetDiscountCents = onSetDiscountCents,
                    onClearCart = onClearCart,
                    onFinalizeSale = onFinalizeSale,
                    modifier = Modifier
                        .width(380.dp)
                        .fillMaxHeight()
                )
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (compactTabIndex == 0 && cartSummary.itemCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_bottom_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${cartSummary.itemCount} item(s) in cart",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Total: ${formatCents(cartSummary.totalCents)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Button(
                                    onClick = { compactTabIndex = 1 },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("checkout_review_cart_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ShoppingCartCheckout,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cart & Pay")
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        SegmentedButton(
                            selected = compactTabIndex == 0,
                            onClick = { compactTabIndex = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("checkout_tab_catalog")
                        ) {
                            Text("1. Items (${filteredProducts.size})")
                        }
                        SegmentedButton(
                            selected = compactTabIndex == 1,
                            onClick = { compactTabIndex = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("checkout_tab_cart")
                        ) {
                            Text("2. Cart (${cartSummary.itemCount})")
                        }
                    }

                    if (compactTabIndex == 0) {
                        CheckoutCatalogPane(
                            productsState = productsState,
                            activeProducts = activeProducts,
                            filteredProducts = filteredProducts,
                            categories = categories,
                            selectedCategory = selectedCategory,
                            onSelectCategory = { selectedCategory = it },
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            cartQtyByProductId = cartQtyByProductId,
                            isProcessing = isProcessing,
                            onAddToCart = onAddToCart,
                            onSeedStarterCatalog = onSeedStarterCatalog,
                            onOpenAddProduct = onOpenAddProduct,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CheckoutPaymentPane(
                            cartSummary = cartSummary,
                            isProcessing = isProcessing,
                            onUpdateCartQuantity = onUpdateCartQuantity,
                            onSetDiscountCents = onSetDiscountCents,
                            onClearCart = onClearCart,
                            onFinalizeSale = onFinalizeSale,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckoutCatalogPane(
    productsState: UiState<List<Product>>,
    activeProducts: List<Product>,
    filteredProducts: List<Product>,
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    cartQtyByProductId: Map<String, Int>,
    isProcessing: Boolean,
    onAddToCart: (Product) -> Unit,
    onSeedStarterCatalog: () -> Unit,
    onOpenAddProduct: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Select inventory items by name or SKU…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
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
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("checkout_search_input")
        )

        if (categories.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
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
                    Text(productsState.message, color = MaterialTheme.colorScheme.error)
                }
            }

            is UiState.Success -> {
                if (activeProducts.isEmpty()) {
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
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("No active inventory items", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = onOpenAddProduct, enabled = !isProcessing) {
                                    Text("Add Product")
                                }
                                OutlinedButton(onClick = onSeedStarterCatalog, enabled = !isProcessing) {
                                    Text(stringResource(R.string.action_load_starter_catalog))
                                }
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
                        TextButton(onClick = {
                            onSearchQueryChange("")
                            onSelectCategory("All")
                        }) {
                            Text("No matches • Reset filters")
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 84.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("checkout_inventory_list")
                    ) {
                        items(filteredProducts, key = { it.id }) { product ->
                            val inCartQty = cartQtyByProductId[product.id] ?: 0
                            val canAdd = !product.isOutOfStock && inCartQty < product.stockQuantity
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    width = if (inCartQty > 0) 1.5.dp else 1.dp,
                                    color = if (inCartQty > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_item_card_${product.sku}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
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
                                            Text(
                                                text = if (product.isOutOfStock) {
                                                    "Out of stock"
                                                } else {
                                                    "${product.stockQuantity} avail"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (product.isOutOfStock) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = product.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatCents(product.priceCents),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    FilledTonalButton(
                                        onClick = { onAddToCart(product) },
                                        enabled = canAdd,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("checkout_add_item_${product.sku}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddShoppingCart,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                product.isOutOfStock -> "Out"
                                                inCartQty > 0 -> "Add ($inCartQty)"
                                                else -> "Add"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckoutPaymentPane(
    cartSummary: CartSummary,
    isProcessing: Boolean,
    onUpdateCartQuantity: (String, Int, Long) -> Unit,
    onSetDiscountCents: (Long) -> Unit,
    onClearCart: () -> Unit,
    onFinalizeSale: (PaymentMethod, Long, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMethod by rememberSaveable { mutableStateOf(PaymentMethod.CARD) }
    var cashTenderText by rememberSaveable { mutableStateOf("") }
    var customerNote by rememberSaveable { mutableStateOf("") }
    var customDiscountMode by rememberSaveable { mutableStateOf(false) }
    var customDiscountText by rememberSaveable { mutableStateOf("") }

    val parsedCashTenderCents = remember(cashTenderText, cartSummary.totalCents) {
        if (cashTenderText.isBlank()) {
            cartSummary.totalCents
        } else {
            ((cashTenderText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
        }
    }
    val changeDueCents = remember(selectedMethod, parsedCashTenderCents, cartSummary.totalCents) {
        if (selectedMethod == PaymentMethod.CASH) {
            (parsedCashTenderCents - cartSummary.totalCents).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    val canFinalize = cartSummary.items.isNotEmpty() && !isProcessing &&
        (selectedMethod != PaymentMethod.CASH || parsedCashTenderCents >= cartSummary.totalCents)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ShoppingCart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Cart (${cartSummary.itemCount})",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            if (cartSummary.items.isNotEmpty()) {
                TextButton(
                    onClick = onClearCart,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("checkout_clear_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        if (cartSummary.items.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Cart is empty", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Select products from the inventory list to calculate total and finalize a sale.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cartSummary.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatCents(item.product.priceCents)} × ${item.quantity} = ${formatCents(item.lineTotalCents)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onUpdateCartQuantity(
                                            item.product.id,
                                            item.quantity - 1,
                                            item.product.stockQuantity
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("checkout_cart_dec_${item.product.sku}")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease ${item.product.name}")
                                }
                                Text(
                                    text = item.quantity.toString(),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                IconButton(
                                    onClick = {
                                        onUpdateCartQuantity(
                                            item.product.id,
                                            item.quantity + 1,
                                            item.product.stockQuantity
                                        )
                                    },
                                    enabled = item.quantity < item.product.stockQuantity,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("checkout_cart_inc_${item.product.sku}")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase ${item.product.name}")
                                }
                            }
                        }
                    }
                }
            }

            // Discounts
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Discount", style = MaterialTheme.typography.labelLarge)
                val presets = listOf(0L to "None", 200L to "$2", 500L to "$5", 1000L to "$10")
                val isPresetSelected = !customDiscountMode && presets.any { it.first == cartSummary.discountCents }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (cents, label) ->
                        FilterChip(
                            selected = !customDiscountMode && cartSummary.discountCents == cents,
                            onClick = {
                                customDiscountMode = false
                                customDiscountText = ""
                                onSetDiscountCents(cents)
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = customDiscountMode || !isPresetSelected,
                        onClick = { customDiscountMode = true },
                        label = { Text("Custom") },
                        modifier = Modifier.testTag("checkout_discount_custom_chip")
                    )
                }
                if (customDiscountMode || !isPresetSelected) {
                    OutlinedTextField(
                        value = customDiscountText,
                        onValueChange = { raw ->
                            customDiscountText = raw
                            val parsedCents = if (raw.isBlank()) {
                                0L
                            } else {
                                ((raw.toDoubleOrNull() ?: 0.0) * 100.0)
                                    .roundToLong()
                                    .coerceIn(0L, cartSummary.subtotalCents)
                            }
                            onSetDiscountCents(parsedCents)
                        },
                        label = { Text("Custom Discount ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_custom_discount_input")
                    )
                }
            }

            // Payment Method
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Payment Method", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        val selected = selectedMethod == method
                        Surface(
                            onClick = { selectedMethod = method },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("checkout_pay_method_${method.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = paymentMethodIcon(method),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(method.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (selectedMethod == PaymentMethod.CASH) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cashTenderText.isBlank(),
                            onClick = { cashTenderText = "" },
                            label = { Text("Exact") }
                        )
                        listOf(1000L to "$10", 2000L to "$20", 5000L to "$50").forEach { (cents, label) ->
                            FilterChip(
                                selected = parsedCashTenderCents == cents && cashTenderText.isNotBlank(),
                                onClick = { cashTenderText = String.format(Locale.US, "%.2f", cents / 100.0) },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = cashTenderText,
                        onValueChange = { cashTenderText = it },
                        label = { Text("Cash Tendered ($)") },
                        placeholder = { Text(String.format(Locale.US, "%.2f", cartSummary.totalCents / 100.0)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_cash_input")
                    )
                    Surface(
                        color = if (parsedCashTenderCents >= cartSummary.totalCents) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (parsedCashTenderCents >= cartSummary.totalCents) "Change Due" else "Insufficient Cash",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = formatCents(changeDueCents),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customerNote,
                onValueChange = { customerNote = it.take(200) },
                label = { Text("Receipt Note (Optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_customer_note_input")
            )
        }

        HorizontalDivider()

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SummaryLine("Subtotal", formatCents(cartSummary.subtotalCents))
            if (cartSummary.discountCents > 0L) {
                SummaryLine("Discount", "-${formatCents(cartSummary.discountCents)}")
            }
            SummaryLine(
                "Tax (${String.format(Locale.US, "%.2f%%", cartSummary.taxRateBps / 100.0)})",
                formatCents(cartSummary.taxCents)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total Due", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = formatCents(cartSummary.totalCents),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("checkout_total_value")
                )
            }
        }

        Button(
            onClick = {
                val tendered = if (selectedMethod == PaymentMethod.CASH) {
                    parsedCashTenderCents
                } else {
                    cartSummary.totalCents
                }
                onFinalizeSale(selectedMethod, tendered, customerNote.ifBlank { null })
            },
            enabled = canFinalize,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("checkout_finalize_button")
        ) {
            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Finalizing Sale…")
            } else {
                Icon(
                    imageVector = Icons.Rounded.PointOfSale,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (cartSummary.items.isEmpty()) {
                        stringResource(R.string.action_finalize_sale)
                    } else {
                        "${stringResource(R.string.action_finalize_sale)} • ${formatCents(cartSummary.totalCents)}"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
