package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.data.CartItem
import com.example.data.OrderStatus
import com.example.data.PaymentMethod
import com.example.data.PosOrder
import com.example.data.Product
import com.example.data.UiState
import com.example.data.aggregateDailySalesRevenue
import com.example.data.local.LocalInventoryEntity
import com.example.ui.CartSummary
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LocalInventoryScreenContent
import com.example.ui.screens.OrderDetailDialog
import com.example.ui.screens.PaymentCheckoutSheet
import com.example.ui.screens.ProductEditorDialog
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.theme.LedgerPOSTheme
import kotlin.math.roundToLong
import com.google.firebase.Timestamp
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PosUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleProducts = listOf(
        Product(
            id = "p1",
            userId = "u1",
            name = "Oat Cortado",
            sku = "BEV-102",
            category = "Beverages",
            priceCents = 525L,
            costCents = 150L,
            stockQuantity = 12L,
            lowStockThreshold = 5L,
            active = true
        ),
        Product(
            id = "p2",
            userId = "u1",
            name = "Canvas Tote",
            sku = "MER-302",
            category = "Merchandise",
            priceCents = 2200L,
            costCents = 700L,
            stockQuantity = 0L,
            lowStockThreshold = 3L,
            active = true
        )
    )

    @Test
    fun registerScreen_displaysActiveProductsAndDisablesOutOfStock() {
        var addedProduct: Product? = null
        val cart = CartSummary(
            items = listOf(CartItem(sampleProducts[0], 1)),
            subtotalCents = 525L,
            discountCents = 0L,
            taxCents = 43L,
            totalCents = 568L,
            itemCount = 1,
            taxRateBps = 825L
        )

        composeRule.setContent {
            LedgerPOSTheme {
                RegisterScreen(
                    productsState = UiState.Success(sampleProducts),
                    cartSummary = cart,
                    isProcessing = false,
                    onAddToCart = { addedProduct = it },
                    onUpdateCartQuantity = { _, _, _ -> },
                    onClearCart = {},
                    onOpenCheckoutSheet = {},
                    onOpenAddProduct = {},
                    onSeedStarterCatalog = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_tile_BEV-102").assertIsEnabled().performClick()
        assertEquals("p1", addedProduct?.id)

        composeRule.onNodeWithTag("product_tile_MER-302").assertIsNotEnabled()
        composeRule.onNodeWithTag("open_checkout_button").assertIsEnabled()
    }

    @Test
    fun paymentCheckoutSheet_cashSelectionAndSubmit() {
        var capturedMethod: PaymentMethod? = null
        var capturedTendered = 0L

        val cart = CartSummary(
            items = listOf(CartItem(sampleProducts[0], 1)),
            subtotalCents = 525L,
            discountCents = 0L,
            taxCents = 43L,
            totalCents = 568L,
            itemCount = 1,
            taxRateBps = 825L
        )

        composeRule.setContent {
            LedgerPOSTheme {
                PaymentCheckoutSheet(
                    cartSummary = cart,
                    isProcessing = false,
                    onUpdateCartQuantity = { _, _, _ -> },
                    onSetDiscountCents = {},
                    onClearCart = {},
                    onProcessPayment = { method, tendered, _ ->
                        capturedMethod = method
                        capturedTendered = tendered
                    },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pay_method_cash").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("$20").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("complete_payment_button").performScrollTo().performClick()

        assertEquals(PaymentMethod.CASH, capturedMethod)
        assertEquals(2000L, capturedTendered)
    }

    @Test
    fun productEditorDialog_savesValidatedProduct() {
        var savedName = ""
        var savedPrice = 0L
        var savedStock = 0L

        composeRule.setContent {
            LedgerPOSTheme {
                ProductEditorDialog(
                    initialProduct = null,
                    isProcessing = false,
                    onSave = { _, name, _, _, priceCents, _, stockQty, _, _, _ ->
                        savedName = name
                        savedPrice = priceCents
                        savedStock = stockQty
                    },
                    onDelete = null,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_name_input").performTextInput("Cold Brew")
        composeRule.onNodeWithTag("product_sku_input").performTextInput("BEV-205")
        composeRule.onNodeWithTag("product_price_input").performTextInput("4.50")
        composeRule.onNodeWithTag("save_product_button").performClick()

        assertEquals("Cold Brew", savedName)
        assertEquals(450L, savedPrice)
        assertEquals(10L, savedStock)
    }

    @Test
    fun inventoryScreen_displaysProductsAndKpis() {
        composeRule.setContent {
            LedgerPOSTheme {
                InventoryScreen(
                    productsState = UiState.Success(sampleProducts),
                    isProcessing = false,
                    onAdjustStock = { _, _ -> },
                    onOpenProductEditor = {},
                    onSeedStarterCatalog = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Oat Cortado").assertExists()
        composeRule.onNodeWithTag("inventory_list").performScrollToNode(hasText("Canvas Tote"))
        composeRule.onNodeWithText("Canvas Tote").assertExists()
    }

    @Test
    fun salesScreen_andOrderDetail_triggerRefundFlow() {
        val sampleOrder = PosOrder(
            id = "o1",
            userId = "u1",
            receiptNumber = "POS-1001",
            status = OrderStatus.COMPLETED.name,
            paymentMethod = PaymentMethod.CARD.name,
            subtotalCents = 525L,
            taxCents = 43L,
            discountCents = 0L,
            totalCents = 568L,
            amountTenderedCents = 568L,
            changeDueCents = 0L,
            itemCount = 1L,
            itemsSummary = "1x Oat Cortado"
        )
        var refundedOrderId = ""

        composeRule.setContent {
            LedgerPOSTheme {
                SalesScreen(
                    ordersState = UiState.Success(listOf(sampleOrder)),
                    onSelectOrder = {}
                )
                OrderDetailDialog(
                    order = sampleOrder,
                    lineItems = emptyList(),
                    isProcessing = false,
                    onRefundOrder = { id, _ -> refundedOrderId = id },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tender_breakdown_card").assertExists()
        composeRule.onNodeWithTag("start_refund_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_refund_button").performScrollTo().performClick()

        assertEquals("o1", refundedOrderId)
    }

    @Test
    fun localInventoryScreen_displaysRoomProductsAndAddsViaFab() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.LocalInventoryDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = com.example.data.local.LocalInventoryRepository(db.localInventoryDao())
            val vm = com.example.ui.LocalInventoryViewModel(repo)

            composeRule.setContent {
                LedgerPOSTheme {
                    com.example.ui.screens.LocalInventoryScreen(viewModel = vm)
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("local_add_product_fab").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("local_product_name_input").performTextInput("Artisan Matcha")
            composeRule.onNodeWithTag("local_product_sku_input").performTextInput("TEA-009")
            composeRule.onNodeWithTag("local_product_price_input").performTextInput("6.75")
            composeRule.onNodeWithTag("local_save_product_button").performClick()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodesWithText("Artisan Matcha").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithText("Artisan Matcha").assertExists()
            composeRule.onNodeWithText("TEA-009").assertExists()
            composeRule.onNodeWithText("$6.75").assertExists()
            composeRule.onNodeWithTag("local_only_badge_TEA-009").assertExists()
        } finally {
            db.close()
        }
    }

    @Test
    fun paymentCheckoutSheet_customDiscountUpdatesCallback() {
        var appliedDiscountCents = -1L
        val cart = CartSummary(
            items = listOf(CartItem(sampleProducts[0], 2)),
            subtotalCents = 1050L,
            discountCents = 0L,
            taxCents = 87L,
            totalCents = 1137L,
            itemCount = 2,
            taxRateBps = 825L
        )

        composeRule.setContent {
            LedgerPOSTheme {
                PaymentCheckoutSheet(
                    cartSummary = cart,
                    isProcessing = false,
                    onUpdateCartQuantity = { _, _, _ -> },
                    onSetDiscountCents = { appliedDiscountCents = it },
                    onClearCart = {},
                    onProcessPayment = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discount_custom_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_discount_input").performScrollTo().performTextInput("1.50")
        composeRule.waitForIdle()

        assertEquals(150L, appliedDiscountCents)
    }

    @Test
    fun localInventoryScreenContent_triggersSyncForUnsyncedItems() {
        var syncTriggered = false
        val items = listOf(
            LocalInventoryEntity(
                id = 1L,
                productName = "Seasonal Beans",
                sku = "COF-888",
                priceCents = 1850L,
                currentStockLevel = 9,
                synced = false
            )
        )

        composeRule.setContent {
            LedgerPOSTheme {
                LocalInventoryScreenContent(
                    products = items,
                    onAddProduct = { _, _, _, _ -> },
                    onAdjustStock = { _, _ -> },
                    onDeleteProduct = {},
                    onSyncPending = { syncTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("local_only_badge_COF-888").assertExists()
        composeRule.onNodeWithTag("local_sync_button").performClick()
        assertEquals(true, syncTriggered)
    }

    @Test
    fun localInventoryScreenContent_filtersProductsByNameAndSku() {
        val items = listOf(
            LocalInventoryEntity(
                id = 1L,
                productName = "Oat Cortado",
                sku = "BEV-102",
                priceCents = 525L,
                currentStockLevel = 12,
                synced = true
            ),
            LocalInventoryEntity(
                id = 2L,
                productName = "Canvas Tote",
                sku = "MER-302",
                priceCents = 2200L,
                currentStockLevel = 6,
                synced = true
            )
        )

        composeRule.setContent {
            LedgerPOSTheme {
                LocalInventoryScreenContent(
                    products = items,
                    onAddProduct = { _, _, _, _ -> },
                    onAdjustStock = { _, _ -> },
                    onDeleteProduct = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Filter by product name
        composeRule.onNodeWithTag("local_inventory_search_input").performTextInput("Cortado")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Oat Cortado").assertExists()
        composeRule.onNodeWithText("Canvas Tote").assertDoesNotExist()

        // Clear search restores both items
        composeRule.onNodeWithTag("local_clear_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasText("Canvas Tote"))
        composeRule.onNodeWithText("Canvas Tote").assertExists()

        // Filter by SKU
        composeRule.onNodeWithTag("local_inventory_search_input").performTextInput("MER-302")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Canvas Tote").assertExists()
        composeRule.onNodeWithText("Oat Cortado").assertDoesNotExist()
    }

    @Test
    fun localInventoryScreenContent_highlightsLowStockBelowUserDefinedThreshold() {
        val items = listOf(
            LocalInventoryEntity(
                id = 1L,
                productName = "Oat Cortado",
                sku = "BEV-102",
                priceCents = 525L,
                currentStockLevel = 8,
                synced = true
            ),
            LocalInventoryEntity(
                id = 2L,
                productName = "Almond Croissant",
                sku = "BAK-201",
                priceCents = 475L,
                currentStockLevel = 3,
                synced = true
            )
        )

        composeRule.setContent {
            LedgerPOSTheme {
                LocalInventoryScreenContent(
                    products = items,
                    onAddProduct = { _, _, _, _ -> },
                    onAdjustStock = { _, _ -> },
                    onDeleteProduct = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Default threshold is < 5: BAK-201 (3 units) is highlighted, BEV-102 (8 units) is not
        composeRule.onNodeWithTag("local_low_stock_notification").assertExists()
        composeRule.onNodeWithTag("local_low_stock_indicator_BEV-102").assertDoesNotExist()
        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasTestTag("local_product_card_BAK-201"))
        composeRule.onNodeWithTag("local_low_stock_indicator_BAK-201").assertExists()

        // Update user-defined threshold to < 10 via the threshold editor dialog
        composeRule.onNodeWithTag("local_threshold_value").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("local_threshold_dialog_input").performTextReplacement("10")
        composeRule.onNodeWithTag("local_threshold_save_button").performClick()
        composeRule.waitForIdle()

        // Both products are now below threshold (< 10) and highlighted
        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasTestTag("local_product_card_BEV-102"))
        composeRule.onNodeWithTag("local_low_stock_indicator_BEV-102").assertExists()
        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasTestTag("local_product_card_BAK-201"))
        composeRule.onNodeWithTag("local_low_stock_indicator_BAK-201").assertExists()
    }

    @Test
    fun inventoryScreen_thresholdOverrideHighlightsProducts() {
        composeRule.setContent {
            LedgerPOSTheme {
                InventoryScreen(
                    productsState = UiState.Success(sampleProducts),
                    isProcessing = false,
                    onAdjustStock = { _, _ -> },
                    onOpenProductEditor = {},
                    onSeedStarterCatalog = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Initially Oat Cortado (12 units, threshold 5) is healthy; Canvas Tote (0 units) is out of stock
        composeRule.onNodeWithTag("inventory_low_stock_notification").assertExists()
        composeRule.onNodeWithTag("inventory_low_stock_indicator_BEV-102").assertDoesNotExist()
        composeRule.onNodeWithTag("inventory_list")
            .performScrollToNode(hasTestTag("inventory_card_MER-302"))
        composeRule.onNodeWithTag("inventory_low_stock_indicator_MER-302").assertExists()

        // Set user-defined threshold override to 15
        composeRule.onNodeWithTag("inventory_threshold_chip").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inventory_threshold_input").performTextReplacement("15")
        composeRule.onNodeWithTag("inventory_threshold_save_button").performClick()
        composeRule.waitForIdle()

        // Oat Cortado (12 < 15) is now highlighted
        composeRule.onNodeWithTag("inventory_list")
            .performScrollToNode(hasTestTag("inventory_card_BEV-102"))
        composeRule.onNodeWithTag("inventory_low_stock_indicator_BEV-102").assertExists()
    }

    @Test
    fun localInventoryScreenContent_salesCartAddsItemsAndCalculatesTotalInRealTime() {
        val items = listOf(
            LocalInventoryEntity(
                id = 1L,
                productName = "Oat Cortado",
                sku = "BEV-102",
                priceCents = 525L,
                currentStockLevel = 5,
                synced = true
            ),
            LocalInventoryEntity(
                id = 2L,
                productName = "Canvas Tote",
                sku = "MER-302",
                priceCents = 2200L,
                currentStockLevel = 0,
                synced = true
            )
        )
        var lastStockDelta = 0

        composeRule.setContent {
            LedgerPOSTheme {
                LocalInventoryScreenContent(
                    products = items,
                    onAddProduct = { _, _, _, _ -> },
                    onAdjustStock = { _, delta -> lastStockDelta = delta },
                    onDeleteProduct = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Add Oat Cortado ($5.25 + 8.25% tax = $5.68)
        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasTestTag("local_product_card_BEV-102"))
        composeRule.onNodeWithTag("local_add_to_cart_BEV-102")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sales_cart_panel").assertExists()
        composeRule.onNodeWithText("Sales Cart (1)").assertExists()
        composeRule.onNodeWithText("Total: $5.68").assertExists()

        // Expand compact cart dock and increment quantity -> 2x $5.25 = $10.50 + 8.25% tax ($0.87) = $11.37
        composeRule.onNodeWithTag("sales_cart_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sales_cart_inc_BEV-102").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sales Cart (2)").assertExists()
        composeRule.onNodeWithText("Total: $11.37").assertExists()

        // Checkout decrements stock by 2
        composeRule.onNodeWithTag("sales_cart_checkout_button").performClick()
        composeRule.waitForIdle()
        assertEquals(-2, lastStockDelta)
    }

    @Test
    fun inventoryScreen_salesCartAddsItemsAndOpensCheckout() {
        var addedProduct: Product? = null
        var checkoutOpened = false
        val activeCart = CartSummary(
            items = listOf(CartItem(sampleProducts[0], 1)),
            subtotalCents = 525L,
            discountCents = 0L,
            taxCents = 43L,
            totalCents = 568L,
            itemCount = 1,
            taxRateBps = 825L
        )

        composeRule.setContent {
            LedgerPOSTheme {
                InventoryScreen(
                    productsState = UiState.Success(sampleProducts),
                    isProcessing = false,
                    onAdjustStock = { _, _ -> },
                    onOpenProductEditor = {},
                    onSeedStarterCatalog = {},
                    cartSummary = activeCart,
                    onAddToCart = { addedProduct = it },
                    onUpdateCartQuantity = { _, _, _ -> },
                    onClearCart = {},
                    onOpenCheckout = { checkoutOpened = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inventory_list")
            .performScrollToNode(hasTestTag("inventory_card_BEV-102"))
        composeRule.onNodeWithTag("inventory_add_to_cart_BEV-102")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals("p1", addedProduct?.id)

        composeRule.onNodeWithTag("sales_cart_panel").assertExists()
        composeRule.onNodeWithText("Total: $5.68").assertExists()
        composeRule.onNodeWithTag("sales_cart_checkout_button").performClick()
        assertEquals(true, checkoutOpened)
    }

    @Test
    fun aggregateDailySalesRevenue_groupsCompletedOrdersChronologicallyAndExcludesRefunded() {
        val day1Morning = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 9, 30, 0) }.time
        val day1Afternoon = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 14, 15, 0) }.time
        val day2Noon = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 2, 12, 0, 0) }.time

        val orders = listOf(
            PosOrder(
                id = "o3",
                receiptNumber = "POS-1003",
                status = OrderStatus.COMPLETED.name,
                totalCents = 2500L,
                createdAt = Timestamp(day2Noon)
            ),
            PosOrder(
                id = "o2",
                receiptNumber = "POS-1002",
                status = OrderStatus.REFUNDED.name,
                totalCents = 9900L,
                createdAt = Timestamp(day2Noon)
            ),
            PosOrder(
                id = "o1b",
                receiptNumber = "POS-1001B",
                status = OrderStatus.COMPLETED.name,
                totalCents = 750L,
                createdAt = Timestamp(day1Afternoon)
            ),
            PosOrder(
                id = "o1a",
                receiptNumber = "POS-1001A",
                status = OrderStatus.COMPLETED.name,
                totalCents = 1250L,
                createdAt = Timestamp(day1Morning)
            )
        )

        val daily = aggregateDailySalesRevenue(orders)
        assertEquals(2, daily.size)
        assertEquals("2026-12-01", daily[0].dateKey)
        assertEquals(2000L, daily[0].revenueCents)
        assertEquals(2, daily[0].orderCount)
        assertEquals("2026-12-02", daily[1].dateKey)
        assertEquals(2500L, daily[1].revenueCents)
        assertEquals(1, daily[1].orderCount)
    }

    @Test
    fun salesScreen_displaysDailyRevenueLineGraphFromDatabaseOrders() {
        val day1 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 10, 0, 0) }.time
        val day2 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 2, 11, 30, 0) }.time

        val orders = listOf(
            PosOrder(
                id = "o2",
                userId = "u1",
                receiptNumber = "POS-1002",
                status = OrderStatus.COMPLETED.name,
                paymentMethod = PaymentMethod.CARD.name,
                totalCents = 4250L,
                itemCount = 3L,
                itemsSummary = "3x Matcha Tonic",
                createdAt = Timestamp(day2)
            ),
            PosOrder(
                id = "o1",
                userId = "u1",
                receiptNumber = "POS-1001",
                status = OrderStatus.COMPLETED.name,
                paymentMethod = PaymentMethod.CASH.name,
                totalCents = 1850L,
                itemCount = 1L,
                itemsSummary = "1x House Blend Beans",
                createdAt = Timestamp(day1)
            )
        )

        composeRule.setContent {
            LedgerPOSTheme {
                SalesScreen(
                    ordersState = UiState.Success(orders),
                    onSelectOrder = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sales_ledger_list")
            .performScrollToNode(hasTestTag("daily_revenue_chart_card"))
        composeRule.onNodeWithTag("daily_revenue_chart_card").assertExists()
        composeRule.onNodeWithTag("daily_revenue_vico_chart").assertExists()
        composeRule.onNodeWithText("Daily Sales Revenue").assertExists()
        composeRule.onNodeWithText("2 active day(s) from database").assertExists()
        composeRule.onNodeWithTag("daily_revenue_peak_badge").assertExists()
    }

    @Test
    fun checkoutScreen_selectsInventoryItemsCalculatesTotalAndFinalizesSale() {
        var finalizedMethod: PaymentMethod? = null
        var finalizedTendered = 0L
        var finalizedNote: String? = null

        composeRule.setContent {
            var cartItems by remember { mutableStateOf<List<CartItem>>(emptyList()) }
            var discountCents by remember { mutableLongStateOf(0L) }
            val subtotal = cartItems.sumOf { it.lineTotalCents }
            val effectiveDiscount = discountCents.coerceIn(0L, subtotal)
            val taxable = (subtotal - effectiveDiscount).coerceAtLeast(0L)
            val tax = ((taxable * 825L) / 10_000.0).roundToLong()
            val summary = CartSummary(
                items = cartItems,
                subtotalCents = subtotal,
                discountCents = effectiveDiscount,
                taxCents = tax,
                totalCents = taxable + tax,
                itemCount = cartItems.sumOf { it.quantity },
                taxRateBps = 825L
            )

            LedgerPOSTheme {
                CheckoutScreen(
                    productsState = UiState.Success(sampleProducts),
                    cartSummary = summary,
                    isProcessing = false,
                    onAddToCart = { product ->
                        val existing = cartItems.firstOrNull { it.product.id == product.id }
                        cartItems = if (existing == null) {
                            cartItems + CartItem(product, 1)
                        } else {
                            cartItems.map {
                                if (it.product.id == product.id) it.copy(quantity = it.quantity + 1) else it
                            }
                        }
                    },
                    onUpdateCartQuantity = { productId, qty, _ ->
                        cartItems = if (qty <= 0) {
                            cartItems.filterNot { it.product.id == productId }
                        } else {
                            cartItems.map {
                                if (it.product.id == productId) it.copy(quantity = qty) else it
                            }
                        }
                    },
                    onSetDiscountCents = { discountCents = it },
                    onClearCart = {
                        cartItems = emptyList()
                        discountCents = 0L
                    },
                    onFinalizeSale = { method, tendered, note ->
                        finalizedMethod = method
                        finalizedTendered = tendered
                        finalizedNote = note
                    },
                    onSeedStarterCatalog = {},
                    onOpenAddProduct = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Out-of-stock item is disabled; in-stock item can be added
        composeRule.onNodeWithTag("checkout_inventory_list")
            .performScrollToNode(hasTestTag("checkout_item_card_MER-302"))
        composeRule.onNodeWithTag("checkout_add_item_MER-302").assertIsNotEnabled()

        composeRule.onNodeWithTag("checkout_inventory_list")
            .performScrollToNode(hasTestTag("checkout_item_card_BEV-102"))
        composeRule.onNodeWithTag("checkout_add_item_BEV-102").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // Switch to cart & payment panel via sticky review button
        composeRule.onNodeWithTag("checkout_review_cart_button").performClick()
        composeRule.waitForIdle()

        // Increment quantity to 2 -> $10.50 + $0.87 tax = $11.37
        composeRule.onNodeWithTag("checkout_cart_inc_BEV-102").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("checkout_total_value").performScrollTo().assertTextEquals("$11.37")

        // Pay with Cash $20.00 and add a note
        composeRule.onNodeWithTag("checkout_pay_method_cash").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("checkout_cash_input").performScrollTo().performTextInput("20.00")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("$8.63").assertExists()

        composeRule.onNodeWithTag("checkout_customer_note_input").performScrollTo().performTextInput("Walk-in")
        composeRule.onNodeWithTag("checkout_finalize_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(PaymentMethod.CASH, finalizedMethod)
        assertEquals(2000L, finalizedTendered)
        assertEquals("Walk-in", finalizedNote)
    }

    @Test
    fun localInventoryScreenContent_editsExistingProduct() {
        var updatedName = ""
        var updatedPriceCents = 0L
        val items = listOf(
            LocalInventoryEntity(
                id = 7L,
                productName = "Oat Cortado",
                sku = "BEV-102",
                priceCents = 525L,
                currentStockLevel = 8,
                lowStockThreshold = 5,
                synced = true
            )
        )

        composeRule.setContent {
            LedgerPOSTheme {
                LocalInventoryScreenContent(
                    products = items,
                    onAddProduct = { _, _, _, _ -> },
                    onAdjustStock = { _, _ -> },
                    onDeleteProduct = {},
                    onUpdateProduct = { _, name, _, priceCents, _, _ ->
                        updatedName = name
                        updatedPriceCents = priceCents
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("local_inventory_list")
            .performScrollToNode(hasTestTag("local_product_card_BEV-102"))
        composeRule.onNodeWithTag("local_edit_product_BEV-102").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("local_product_name_input").performTextReplacement("Iced Oat Cortado")
        composeRule.onNodeWithTag("local_product_price_input").performTextReplacement("5.95")
        composeRule.onNodeWithTag("local_save_product_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Iced Oat Cortado", updatedName)
        assertEquals(595L, updatedPriceCents)
    }
}
