package com.example.vigil.feature.hero

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.ItemSlot
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.color

/**
 * Các thành phần UI trang bị & túi đồ RPG (EquipmentSlotBox, InventoryGridSlot, StatCompareRow và các hộp thoại thao tác).
 * Tầng: Screen / UI Components (feature/hero).
 * Hiển thị ô trang bị, lưới túi đồ và dialog so sánh/chọn đồ không giữ nghiệp vụ dữ liệu.
 */
@Composable
fun EquipmentSlotBox(
    slot: ItemSlot,
    equipped: InventoryItem?,
    onClick: () -> Unit
) {
    val borderColor = if (equipped != null) equipped.item.rarity.color else C.Border
    val bgColor = if (equipped != null) equipped.item.rarity.color.copy(alpha = 0.12f) else Color(0xFF0F0D22)

    Box(
        Modifier
            .size(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(if (equipped != null) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (equipped != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(equipped.item.icon, fontSize = 26.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    equipped.item.name,
                    color = equipped.item.rarity.color,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(equipped.item.rarity.color)
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(slot.icon, fontSize = 22.sp, modifier = Modifier.alpha(0.35f))
                Spacer(Modifier.height(2.dp))
                Text(slot.label, color = C.Muted, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            }
            Text(
                "+",
                color = C.Muted.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp)
            )
        }
    }
}

@Composable
fun InventoryGridSlot(
    invItem: InventoryItem,
    onClick: () -> Unit
) {
    val item = invItem.item
    val borderColor = if (invItem.isEquipped) C.Green else item.rarity.color
    val bgColor = if (invItem.isEquipped) Color(0xFF13231D) else Color(0xFF110E24)

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(
                if (invItem.isEquipped) 2.dp else 1.2.dp,
                borderColor,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(item.icon, fontSize = 28.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                item.name,
                color = item.rarity.color,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                "⚡+${item.combatPower}",
                color = C.Yellow,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (invItem.isEquipped) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(4.dp))
                    .background(C.Green)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text("E", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun StatCompareRow(
    label: String,
    newVal: Int,
    oldVal: Int?,
    color: Color
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("+$newVal", color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (oldVal != null) {
                val diff = newVal - oldVal
                if (diff > 0) {
                    Text(" (▲ +$diff)", color = C.Green, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp))
                } else if (diff < 0) {
                    Text(" (▼ $diff)", color = C.Pink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp))
                } else {
                    Text(" (=)", color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

@Composable
fun ItemInspectDialog(
    currentInv: InventoryItem,
    equippedSameSlot: InventoryItem?,
    onDismiss: () -> Unit,
    onEquip: () -> Unit,
    onUnequip: () -> Unit,
    onSell: () -> Unit
) {
    val item = currentInv.item
    val isCurrentlyEquipped = currentInv.isEquipped

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(C.Card)
                .border(2.dp, item.rarity.color, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(18.dp)
        ) {
            // Header: Item Icon + Name + Rarity + Slot
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(item.rarity.color.copy(alpha = 0.15f))
                        .border(2.dp, item.rarity.color, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.icon, fontSize = 34.sp)
                }

                Spacer(Modifier.width(14.dp))

                Column(Modifier.weight(1f)) {
                    Text(item.name, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Chip(item.rarity.label, item.rarity.color)
                        Chip(item.slot.label, C.Blue)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // So sánh chỉ số Lực Chiến
            if (isCurrentlyEquipped) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF132B20))
                        .border(1.dp, C.Green, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("👑 ĐANG TRANG BỊ TRÊN NGƯỜI", color = C.Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("+${item.combatPower} CP", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }
                }
            } else if (equippedSameSlot != null) {
                val oldItem = equippedSameSlot.item
                val cpDiff = item.combatPower - oldItem.combatPower
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (cpDiff >= 0) Color(0xFF162B1D) else Color(0xFF2E1720))
                        .border(1.dp, if (cpDiff >= 0) C.Green else C.Pink, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "So với: ${oldItem.name}",
                                color = C.Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (cpDiff > 0) "▲ Tăng +$cpDiff Lực Chiến"
                                else if (cpDiff < 0) "▼ Giảm ${-cpDiff} Lực Chiến"
                                else "= Ngang bằng Lực Chiến",
                                color = if (cpDiff >= 0) C.Green else C.Pink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Text("⚡ ${item.combatPower} CP", color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF262040))
                        .border(1.dp, C.Purple, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⚡ Ô ${item.slot.label} đang trống!", color = C.Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("+${item.combatPower} CP", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Chi tiết các thuộc tính (STR, END, PRE, LUCK)
            val oldItem = if (!isCurrentlyEquipped) equippedSameSlot?.item else null
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0F0D22))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCompareRow("💪 Sức Mạnh (STR)", item.bonusStr, oldItem?.bonusStr, C.Orange)
                StatCompareRow("🛡️ Sức Bền (END)", item.bonusEnd, oldItem?.bonusEnd, C.Green)
                StatCompareRow("🎯 Chính Xác (PRE)", item.bonusPre, oldItem?.bonusPre, C.Blue)
                StatCompareRow("🍀 Vận May (LUCK)", item.bonusLuck, oldItem?.bonusLuck, C.Yellow)
            }

            Spacer(Modifier.height(10.dp))

            // Cốt truyện / Mô tả
            if (item.description.isNotEmpty()) {
                Text(
                    "\"${item.description}\"",
                    color = C.Muted,
                    fontSize = 12.sp,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(12.dp))
            }

            // Thao tác nút bấm
            if (isCurrentlyEquipped) {
                BigButton("Tháo Món Này Ra", C.Pink) { onUnequip() }
                Spacer(Modifier.height(8.dp))
                BigButton("Đóng", C.Border, C.Text) { onDismiss() }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2A1C20))
                            .border(1.dp, C.Border, RoundedCornerShape(14.dp))
                            .clickable { onSell() }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Bán +${item.sellPriceGold} 🪙", color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    Box(
                        Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(C.Orange)
                            .clickable { onEquip() }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (equippedSameSlot != null) "Thay Thế ⚔️" else "Trang Bị ⚔️",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                BigButton("Đóng", C.Border, C.Text) { onDismiss() }
            }
        }
    }
}

@Composable
fun EquipSlotPickerDialog(
    targetSlot: ItemSlot,
    candidates: List<InventoryItem>,
    onDismiss: () -> Unit,
    onEquip: (InventoryItem) -> Unit,
    onGoToShop: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(C.Card)
                .border(1.5.dp, C.Border, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(18.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(targetSlot.icon, fontSize = 24.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("Chọn ${targetSlot.label}", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Text("${candidates.size} món có sẵn", color = C.Muted, fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))

            if (candidates.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F0D22))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Chưa có món ${targetSlot.label} nào trong kho!", color = C.Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Chip("🛒 Mua Tại Cửa Hàng", C.Yellow) { onGoToShop() }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    candidates.forEach { cand ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0F0D22))
                                .border(1.dp, cand.item.rarity.color.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .clickable { onEquip(cand) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cand.item.rarity.color.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(cand.item.icon, fontSize = 22.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(cand.item.name, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(cand.item.rarity.label, color = cand.item.rarity.color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("⚡ +${cand.item.combatPower} CP", color = C.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                "Mặc ⚔️",
                                color = C.Orange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(C.Orange.copy(alpha = 0.18f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            BigButton("Đóng", C.Border, C.Text) { onDismiss() }
        }
    }
}
