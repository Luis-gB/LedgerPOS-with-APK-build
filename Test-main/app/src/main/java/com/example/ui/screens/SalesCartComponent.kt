package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.formatCents
import com.example.ui.CartSummary
import java.util.Locale

data class SalesCartLine(
    val id: String,
    val name: String,
    val sku: String,
    val unitPriceCents: Long,
    val quantity: Int,
    val maxStock: Int
) {
    val lineTotalCents: Long
        get() = unitPriceCents * quantity
}

data class SalesCartState(
    val lines: List<SalesCartLine> = emptyList(),
    val subtotalCents: Long = 0L,
    val discountCents: Long = 0L,
    val taxCents: Long = 0L,
    val totalCents: Long = 0L,
    val itemCount: Int = 0,
    val taxRateBps: Long = 825L
)

fun CartSummary.toSalesCartState(): SalesCartState = SalesCartState(
    lines = items.map { item ->
        SalesCartLine(
            id = item.product.id,
            name = item.product.name,
            sku = item.product.sku,
            unitPriceCents = item.product.priceCents,
            quantity = item.quantity,
            maxStock = item.product.stockQuantity.toInt()
        )
    },
    subtotalCents = subtotalCents,
    discountCents = discountCents,
    taxCents = taxCents,
    totalCents = totalCents,
    itemCount = itemCount,
    taxRateBps = taxRateBps
)

@Composable
fun SalesCartPanel(
    cartState: SalesCartState,
    onUpdateQuantity: (id: String, newQty: Int) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier,
    checkoutLabel: String = "Checkout",
    isWidePanel: Boolean = false
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    if (isWidePanel) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier
                .width(332.dp)
                .fillMaxHeight()
                .testTag("sales_cart_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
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
                            text = "Sales Cart (${cartState.itemCount})",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    if (cartState.lines.isNotEmpty()) {
                        TextButton(
                            onClick = onClearCart,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sales_cart_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                if (cartState.lines.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ShoppingCart,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Text(
                                text = "Add inventory items to start a sale",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(cartState.lines, key = { it.id }) { line ->
                            SalesCartLineRow(
                                line = line,
                                onDecrement = { onUpdateQuantity(line.id, line.quantity - 1) },
                                onIncrement = { onUpdateQuantity(line.id, line.quantity + 1) }
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                SalesCartTotalsSummary(cartState = cartState)

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onCheckout,
                    enabled = cartState.lines.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sales_cart_checkout_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PointOfSale,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (cartState.lines.isEmpty()) {
                            "Select Items"
                        } else {
                            "$checkoutLabel • ${formatCents(cartState.totalCents)}"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = modifier
                .fillMaxWidth()
                .testTag("sales_cart_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingCart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Sales Cart (${cartState.itemCount})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Total: ${formatCents(cartState.totalCents)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("sales_cart_total")
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TextButton(
                            onClick = onClearCart,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sales_cart_clear_button")
                        ) {
                            Text("Clear")
                        }
                        Button(
                            onClick = onCheckout,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sales_cart_checkout_button")
                        ) {
                            Text(
                                text = checkoutLabel,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sales_cart_toggle")
                        ) {
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Rounded.KeyboardArrowDown
                                } else {
                                    Icons.Rounded.KeyboardArrowUp
                                },
                                contentDescription = if (expanded) "Collapse sales cart" else "Expand sales cart"
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider()

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 156.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(cartState.lines, key = { it.id }) { line ->
                                SalesCartLineRow(
                                    line = line,
                                    onDecrement = { onUpdateQuantity(line.id, line.quantity - 1) },
                                    onIncrement = { onUpdateQuantity(line.id, line.quantity + 1) }
                                )
                            }
                        }

                        HorizontalDivider()

                        SalesCartTotalsSummary(cartState = cartState)
                    }
                }
            }
        }
    }
}

@Composable
private fun SalesCartLineRow(
    line: SalesCartLine,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sales_cart_line_${line.sku}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = line.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatCents(line.unitPriceCents)} × ${line.quantity} = ${formatCents(line.lineTotalCents)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sales_cart_dec_${line.sku}")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease ${line.name} quantity")
            }
            Text(
                text = line.quantity.toString(),
                style = MaterialTheme.typography.labelLarge
            )
            IconButton(
                onClick = onIncrement,
                enabled = line.quantity < line.maxStock,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sales_cart_inc_${line.sku}")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase ${line.name} quantity")
            }
        }
    }
}

@Composable
private fun SalesCartTotalsSummary(cartState: SalesCartState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SummaryLine("Subtotal", formatCents(cartState.subtotalCents))
        if (cartState.discountCents > 0L) {
            SummaryLine("Discount", "-${formatCents(cartState.discountCents)}")
        }
        SummaryLine(
            "Tax (${String.format(Locale.US, "%.2f%%", cartState.taxRateBps / 100.0)})",
            formatCents(cartState.taxCents)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = formatCents(cartState.totalCents),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("sales_cart_total_amount")
            )
        }
    }
}
