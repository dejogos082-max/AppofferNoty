package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

/**
 * 18 Material Rounded icon options synchronized 1:1 with `isValidCategoryIconKey` in firestore.rules.
 */
val CategoryIconOptions: List<CategoryIconOption> = listOf(
    CategoryIconOption("DEVICES", "Tech", Icons.Rounded.Devices),
    CategoryIconOption("HEADPHONES", "Áudio", Icons.Rounded.Headphones),
    CategoryIconOption("HOME", "Casa", Icons.Rounded.Home),
    CategoryIconOption("SPORTS_ESPORTS", "Games", Icons.Rounded.SportsEsports),
    CategoryIconOption("SMARTPHONE", "Celular", Icons.Rounded.Smartphone),
    CategoryIconOption("LAPTOP", "Notebook", Icons.Rounded.LaptopMac),
    CategoryIconOption("CHECKROOM", "Moda", Icons.Rounded.Checkroom),
    CategoryIconOption("FITNESS", "Esportes", Icons.Rounded.FitnessCenter),
    CategoryIconOption("SPA", "Beleza", Icons.Rounded.Spa),
    CategoryIconOption("DIRECTIONS_CAR", "Auto", Icons.Rounded.DirectionsCar),
    CategoryIconOption("SHOPPING_BASKET", "Mercado", Icons.Rounded.ShoppingBasket),
    CategoryIconOption("PETS", "Pets", Icons.Rounded.Pets),
    CategoryIconOption("MENU_BOOK", "Livros", Icons.Rounded.MenuBook),
    CategoryIconOption("BUILD", "Ferram.", Icons.Rounded.Build),
    CategoryIconOption("FLIGHT", "Viagem", Icons.Rounded.Flight),
    CategoryIconOption("TOYS", "Infantil", Icons.Rounded.Toys),
    CategoryIconOption("WORK", "Escritório", Icons.Rounded.Work),
    CategoryIconOption("LOCAL_OFFER", "Oferta", Icons.Rounded.LocalOffer)
)

private val IconByKey: Map<String, ImageVector> = CategoryIconOptions.associate { it.key to it.icon }

fun categoryIconFor(iconKey: String, categoryName: String = ""): ImageVector {
    IconByKey[iconKey.trim().uppercase()]?.let { return it }
    val normalized = categoryName.trim().lowercase()
    return when {
        normalized.contains("tec") || normalized.contains("info") -> Icons.Rounded.Devices
        normalized.contains("áudio") || normalized.contains("audio") || normalized.contains("fone") -> Icons.Rounded.Headphones
        normalized.contains("casa") || normalized.contains("cozinha") || normalized.contains("design") -> Icons.Rounded.Home
        normalized.contains("game") || normalized.contains("jogo") -> Icons.Rounded.SportsEsports
        normalized.contains("smart") || normalized.contains("cel") -> Icons.Rounded.Smartphone
        normalized.contains("note") || normalized.contains("pc") -> Icons.Rounded.LaptopMac
        normalized.contains("moda") || normalized.contains("roupa") -> Icons.Rounded.Checkroom
        normalized.contains("esport") || normalized.contains("fit") -> Icons.Rounded.FitnessCenter
        normalized.contains("belez") || normalized.contains("saúde") || normalized.contains("perfum") -> Icons.Rounded.Spa
        normalized.contains("auto") || normalized.contains("carro") -> Icons.Rounded.DirectionsCar
        normalized.contains("pet") || normalized.contains("cachorro") -> Icons.Rounded.Pets
        normalized.contains("livro") || normalized.contains("papel") -> Icons.Rounded.MenuBook
        normalized.contains("ferram") || normalized.contains("obra") -> Icons.Rounded.Build
        normalized.contains("viag") || normalized.contains("mala") -> Icons.Rounded.Flight
        normalized.contains("infantil") || normalized.contains("brinq") -> Icons.Rounded.Toys
        normalized.contains("escrit") || normalized.contains("trab") -> Icons.Rounded.Work
        normalized.contains("merc") || normalized.contains("alim") -> Icons.Rounded.ShoppingBasket
        else -> Icons.Rounded.LocalOffer
    }
}
