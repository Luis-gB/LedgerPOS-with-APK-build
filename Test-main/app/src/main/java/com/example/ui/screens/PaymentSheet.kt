package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CompletedReceipt
import com.example.data.PaymentMethod
import com.example.data.formatCents
import com.example.ui.CartSummary
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaymentCheckoutSheet(
    cartSummary: CartSummary,
    isProcessing: Boolean,
    onUpdateCartQuantity: (String, Int, Long) -> Unit,
    onSetDiscountCents: (Long) -> Unit,
    onClearCart: () -> Unit,
    onProcessPayment: (PaymentMethod, Long, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
    val canComplete = cartSummary.items.isNotEmpty() && !isProcessing &&
        (selectedMethod != PaymentMethod.CASH || parsedCashTenderCents >= cartSummary.totalCents)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Checkout & Payment",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (cartSummary.items.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearCart()
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }

            // Line Items Review
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cartSummary.items, key = { it.product.id }) { item ->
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
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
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
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                }
                            }
                        }
                    }
                }
            }

            // Quick & Custom Discount Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Order Discount",
                    style = MaterialTheme.typography.labelLarge
                )
                val presetDiscounts = listOf(0L to "None", 200L to "$2", 500L to "$5", 1000L to "$10")
                val isPresetSelected = !customDiscountMode && presetDiscounts.any { it.first == cartSummary.discountCents }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetDiscounts.forEach { (cents, label) ->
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
                        onClick = {
                            customDiscountMode = true
                            if (cartSummary.discountCents > 0L && customDiscountText.isBlank()) {
                                customDiscountText = String.format(Locale.US, "%.2f", cartSummary.discountCents / 100.0)
                            }
                        },
                        label = { Text("Custom") },
                        modifier = Modifier.testTag("discount_custom_chip")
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
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_discount_input")
                    )
                }
            }

            // Payment Method Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Payment Method",
                    style = MaterialTheme.typography.labelLarge
                )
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
                                .testTag("pay_method_${method.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = paymentMethodIcon(method),
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = method.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Cash Tender Calculator
            if (selectedMethod == PaymentMethod.CASH) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cash Tendered",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cashTenderText.isBlank(),
                            onClick = { cashTenderText = "" },
                            label = { Text("Exact (${formatCents(cartSummary.totalCents)})") }
                        )
                        listOf(1000L to "$10", 2000L to "$20", 5000L to "$50", 10000L to "$100").forEach { (cents, label) ->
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
                        label = { Text("Custom Cash Amount ($)") },
                        placeholder = { Text(String.format(Locale.US, "%.2f", cartSummary.totalCents / 100.0)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (parsedCashTenderCents >= cartSummary.totalCents) "Change Due" else "Insufficient Cash",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = formatCents(changeDueCents),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customerNote,
                onValueChange = { customerNote = it.take(200) },
                label = { Text("Customer / Receipt Note (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SummaryLine("Subtotal", formatCents(cartSummary.subtotalCents))
                if (cartSummary.discountCents > 0) {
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
                    Text("Total Due", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = formatCents(cartSummary.totalCents),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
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
                    onProcessPayment(selectedMethod, tendered, customerNote)
                },
                enabled = canComplete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("complete_payment_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Processing Transaction…")
                } else {
                    Text(
                        text = "${stringResource(R.string.action_complete_payment)} • ${formatCents(cartSummary.totalCents)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun CompletedReceiptDialog(
    receipt: CompletedReceipt,
    storeName: String,
    onDismiss: () -> Unit
) {
    val order = receipt.order
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Payment Approved",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${order.receiptNumber} • $storeName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        receipt.lineItems.forEach { li ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${li.quantity}× ${li.productName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatCents(li.lineTotalCents),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        SummaryLine("Subtotal", formatCents(order.subtotalCents))
                        if (order.discountCents > 0) {
                            SummaryLine("Discount", "-${formatCents(order.discountCents)}")
                        }
                        SummaryLine("Tax", formatCents(order.taxCents))
                        SummaryLine("Paid (${order.paymentMethodEnum().label})", formatCents(order.totalCents))
                        if (order.paymentMethodEnum() == PaymentMethod.CASH) {
                            SummaryLine("Tendered", formatCents(order.amountTenderedCents))
                            SummaryLine("Change Due", formatCents(order.changeDueCents))
                        }
                    }
                }
                Text(
                    text = "Inventory counts have been updated in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("receipt_new_sale_button")
            ) {
                Text("Start New Sale")
            }
        }
    )
}

internal fun paymentMethodIcon(method: PaymentMethod): ImageVector = when (method) {
    PaymentMethod.CARD -> Icons.Rounded.CreditCard
    PaymentMethod.TAP_TO_PAY -> Icons.Rounded.Contactless
    PaymentMethod.CASH -> Icons.Rounded.Payments
    PaymentMethod.DIGITAL_WALLET -> Icons.Rounded.AccountBalanceWallet
}
