package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TabletMac
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Yard
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.Normalizer

enum class CategoryIconGroup(val label: String) {
    ALL("Todos"),
    TECH("Tech"),
    HOME("Casa"),
    STYLE("Estilo"),
    LEISURE("Lazer"),
    DAILY("Dia a Dia"),
    DEALS("Ofertas")
}

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val group: CategoryIconGroup = CategoryIconGroup.DEALS,
    val keywords: String = ""
)

/**
 * 39 curated Material Rounded icon options synchronized 1:1 with `ValidCategoryIconKeys`
 * in Models.kt and `isValidCategoryIconKey` in firestore.rules.
 */
val CategoryIconOptions: List<CategoryIconOption> = listOf(
    // Tech (9)
    CategoryIconOption("DEVICES", "Tech", Icons.Rounded.Devices, CategoryIconGroup.TECH, "tecnologia informatica eletronicos gadgets"),
    CategoryIconOption("SMARTPHONE", "Celular", Icons.Rounded.Smartphone, CategoryIconGroup.TECH, "smartphone telefone mobile"),
    CategoryIconOption("LAPTOP", "Notebook", Icons.Rounded.LaptopMac, CategoryIconGroup.TECH, "computador pc laptop ultrabook"),
    CategoryIconOption("HEADPHONES", "Áudio", Icons.Rounded.Headphones, CategoryIconGroup.TECH, "fone ouvido som caixa headset"),
    CategoryIconOption("SPORTS_ESPORTS", "Games", Icons.Rounded.SportsEsports, CategoryIconGroup.TECH, "jogos console controle gamer"),
    CategoryIconOption("TV", "TV & Vídeo", Icons.Rounded.Tv, CategoryIconGroup.TECH, "televisao monitor tela smart tv"),
    CategoryIconOption("WATCH", "Relógio", Icons.Rounded.Watch, CategoryIconGroup.TECH, "smartwatch pulseira relogio"),
    CategoryIconOption("CAMERA", "Câmera", Icons.Rounded.PhotoCamera, CategoryIconGroup.TECH, "fotografia foto lente video"),
    CategoryIconOption("TABLET", "Tablet", Icons.Rounded.TabletMac, CategoryIconGroup.TECH, "tablet leitura tela"),

    // Casa (6)
    CategoryIconOption("HOME", "Casa", Icons.Rounded.Home, CategoryIconGroup.HOME, "lar decoracao design ambiente"),
    CategoryIconOption("KITCHEN", "Cozinha", Icons.Rounded.Kitchen, CategoryIconGroup.HOME, "eletrodomesticos geladeira panela"),
    CategoryIconOption("CHAIR", "Móveis", Icons.Rounded.Chair, CategoryIconGroup.HOME, "cadeira sofa mesa conforto"),
    CategoryIconOption("LIGHTBULB", "Iluminação", Icons.Rounded.Lightbulb, CategoryIconGroup.HOME, "lampada led luminaria smart"),
    CategoryIconOption("YARD", "Jardim", Icons.Rounded.Yard, CategoryIconGroup.HOME, "plantas quintal area externa"),
    CategoryIconOption("CLEANING", "Limpeza", Icons.Rounded.CleaningServices, CategoryIconGroup.HOME, "aspirador robo higiene casa"),

    // Moda & Beleza (6)
    CategoryIconOption("CHECKROOM", "Moda", Icons.Rounded.Checkroom, CategoryIconGroup.STYLE, "roupas vestuario camiseta calcados"),
    CategoryIconOption("SPA", "Beleza", Icons.Rounded.Spa, CategoryIconGroup.STYLE, "perfume skincare cosmeticos"),
    CategoryIconOption("DIAMOND", "Joias", Icons.Rounded.Diamond, CategoryIconGroup.STYLE, "luxo acessorios aneis brilho"),
    CategoryIconOption("FACE", "Cuidados", Icons.Rounded.Face, CategoryIconGroup.STYLE, "maquiagem cabelo rosto pele"),
    CategoryIconOption("MEDICAL", "Saúde", Icons.Rounded.HealthAndSafety, CategoryIconGroup.STYLE, "farmacia bem estar vitaminas"),
    CategoryIconOption("SHOPPING_BAG", "Acessórios", Icons.Rounded.ShoppingBag, CategoryIconGroup.STYLE, "bolsas mochilas carteiras"),

    // Esportes & Lazer (6)
    CategoryIconOption("FITNESS", "Esportes", Icons.Rounded.FitnessCenter, CategoryIconGroup.LEISURE, "academia treino corrida suplementos"),
    CategoryIconOption("BIKE", "Bicicleta", Icons.AutoMirrored.Rounded.DirectionsBike, CategoryIconGroup.LEISURE, "ciclismo pedal mobilidade"),
    CategoryIconOption("CAMPING", "Camping", Icons.Rounded.Forest, CategoryIconGroup.LEISURE, "aventura trilha natureza barraca"),
    CategoryIconOption("MUSIC", "Música", Icons.Rounded.MusicNote, CategoryIconGroup.LEISURE, "instrumentos violao teclado"),
    CategoryIconOption("TOYS", "Infantil", Icons.Rounded.Toys, CategoryIconGroup.LEISURE, "brinquedos criancas bebe jogos"),
    CategoryIconOption("MOVIE", "Cinema", Icons.Rounded.Movie, CategoryIconGroup.LEISURE, "filmes streaming entretenimento"),

    // Dia a Dia (8)
    CategoryIconOption("DIRECTIONS_CAR", "Auto", Icons.Rounded.DirectionsCar, CategoryIconGroup.DAILY, "carro moto automotivo pneu"),
    CategoryIconOption("SHOPPING_BASKET", "Mercado", Icons.Rounded.ShoppingBasket, CategoryIconGroup.DAILY, "supermercado alimentos bebidas"),
    CategoryIconOption("COFFEE", "Gourmet", Icons.Rounded.LocalCafe, CategoryIconGroup.DAILY, "cafe cafeteira gastronomia"),
    CategoryIconOption("PETS", "Pets", Icons.Rounded.Pets, CategoryIconGroup.DAILY, "cachorro gato racao petshop"),
    CategoryIconOption("MENU_BOOK", "Livros", Icons.AutoMirrored.Rounded.MenuBook, CategoryIconGroup.DAILY, "leitura papelaria estudos"),
    CategoryIconOption("BUILD", "Ferram.", Icons.Rounded.Build, CategoryIconGroup.DAILY, "ferramentas obra furadeira reforma"),
    CategoryIconOption("FLIGHT", "Viagem", Icons.Rounded.Flight, CategoryIconGroup.DAILY, "mala turismo passagens hotel"),
    CategoryIconOption("WORK", "Escritório", Icons.Rounded.Work, CategoryIconGroup.DAILY, "home office trabalho cadeira mesa"),

    // Ofertas & Especiais (4)
    CategoryIconOption("LOCAL_OFFER", "Oferta", Icons.Rounded.LocalOffer, CategoryIconGroup.DEALS, "promocao desconto cupom tag"),
    CategoryIconOption("GIFT", "Presentes", Icons.Rounded.CardGiftcard, CategoryIconGroup.DEALS, "datas especiais kits brindes"),
    CategoryIconOption("BOLT", "Relâmpago", Icons.Rounded.Bolt, CategoryIconGroup.DEALS, "flash rapido urgente energia"),
    CategoryIconOption("STAR", "VIP", Icons.Rounded.Star, CategoryIconGroup.DEALS, "destaque top premium favoritos")
)

private val IconByKey: Map<String, ImageVector> = CategoryIconOptions.associate { it.key to it.icon }
private val DiacriticsRegex = Regex("\\p{Mn}+")

private fun normalizeSearchToken(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
    return DiacriticsRegex.replace(decomposed, "")
}

fun filterCategoryIconOptions(
    query: String,
    group: CategoryIconGroup
): List<CategoryIconOption> {
    val cleanQuery = normalizeSearchToken(query)
    return CategoryIconOptions.filter { option ->
        val matchesGroup = group == CategoryIconGroup.ALL || option.group == group
        val matchesQuery = cleanQuery.isBlank() ||
            normalizeSearchToken(option.label).contains(cleanQuery) ||
            normalizeSearchToken(option.key).contains(cleanQuery) ||
            normalizeSearchToken(option.keywords).contains(cleanQuery) ||
            normalizeSearchToken(option.group.label).contains(cleanQuery)
        matchesGroup && matchesQuery
    }
}

fun categoryIconOptionFor(iconKey: String): CategoryIconOption {
    val normalized = iconKey.trim().uppercase()
    return CategoryIconOptions.firstOrNull { it.key == normalized }
        ?: CategoryIconOptions.last { it.key == "LOCAL_OFFER" }
}

fun categoryIconFor(iconKey: String, categoryName: String = ""): ImageVector {
    IconByKey[iconKey.trim().uppercase()]?.let { return it }
    val normalized = categoryName.trim().lowercase()
    return when {
        normalized.contains("tec") || normalized.contains("info") -> Icons.Rounded.Devices
        normalized.contains("áudio") || normalized.contains("audio") || normalized.contains("fone") -> Icons.Rounded.Headphones
        normalized.contains("cozinha") || normalized.contains("eletro") -> Icons.Rounded.Kitchen
        normalized.contains("móv") || normalized.contains("mov") || normalized.contains("cadeira") -> Icons.Rounded.Chair
        normalized.contains("ilumin") || normalized.contains("lâmp") || normalized.contains("lamp") -> Icons.Rounded.Lightbulb
        normalized.contains("jard") || normalized.contains("plant") -> Icons.Rounded.Yard
        normalized.contains("limp") || normalized.contains("aspir") -> Icons.Rounded.CleaningServices
        normalized.contains("casa") || normalized.contains("design") -> Icons.Rounded.Home
        normalized.contains("game") || normalized.contains("jogo") -> Icons.Rounded.SportsEsports
        normalized.contains("tv") || normalized.contains("monitor") -> Icons.Rounded.Tv
        normalized.contains("relóg") || normalized.contains("relog") || normalized.contains("watch") -> Icons.Rounded.Watch
        normalized.contains("câmer") || normalized.contains("camer") || normalized.contains("foto") -> Icons.Rounded.PhotoCamera
        normalized.contains("tablet") -> Icons.Rounded.TabletMac
        normalized.contains("smart") || normalized.contains("cel") -> Icons.Rounded.Smartphone
        normalized.contains("note") || normalized.contains("pc") -> Icons.Rounded.LaptopMac
        normalized.contains("joia") || normalized.contains("luxo") -> Icons.Rounded.Diamond
        normalized.contains("saúd") || normalized.contains("saud") || normalized.contains("farm") -> Icons.Rounded.HealthAndSafety
        normalized.contains("bolsa") || normalized.contains("acess") -> Icons.Rounded.ShoppingBag
        normalized.contains("moda") || normalized.contains("roupa") -> Icons.Rounded.Checkroom
        normalized.contains("bike") || normalized.contains("bicicl") -> Icons.AutoMirrored.Rounded.DirectionsBike
        normalized.contains("camp") || normalized.contains("trilh") -> Icons.Rounded.Forest
        normalized.contains("músic") || normalized.contains("music") -> Icons.Rounded.MusicNote
        normalized.contains("esport") || normalized.contains("fit") -> Icons.Rounded.FitnessCenter
        normalized.contains("belez") || normalized.contains("perfum") -> Icons.Rounded.Spa
        normalized.contains("auto") || normalized.contains("carro") -> Icons.Rounded.DirectionsCar
        normalized.contains("café") || normalized.contains("cafe") || normalized.contains("gourmet") -> Icons.Rounded.LocalCafe
        normalized.contains("pet") || normalized.contains("cachorro") -> Icons.Rounded.Pets
        normalized.contains("livro") || normalized.contains("papel") -> Icons.AutoMirrored.Rounded.MenuBook
        normalized.contains("ferram") || normalized.contains("obra") -> Icons.Rounded.Build
        normalized.contains("viag") || normalized.contains("mala") -> Icons.Rounded.Flight
        normalized.contains("infantil") || normalized.contains("brinq") -> Icons.Rounded.Toys
        normalized.contains("escrit") || normalized.contains("trab") -> Icons.Rounded.Work
        normalized.contains("merc") || normalized.contains("alim") -> Icons.Rounded.ShoppingBasket
        normalized.contains("present") || normalized.contains("kit") -> Icons.Rounded.CardGiftcard
        normalized.contains("relâmp") || normalized.contains("flash") -> Icons.Rounded.Bolt
        normalized.contains("vip") || normalized.contains("destaq") -> Icons.Rounded.Star
        else -> Icons.Rounded.LocalOffer
    }
}
