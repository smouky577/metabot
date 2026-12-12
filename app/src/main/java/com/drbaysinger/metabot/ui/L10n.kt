package com.drbaysinger.metabot.ui

import com.drbaysinger.metabot.meta.Group

class L10n(val bulgarian: Boolean) {
    private fun t(bg: String, en: String) = if (bulgarian) bg else en

    val pick = t("Избери снимки", "Pick photos")
    val fromLink = t("От линк", "From link")
    val linkTitle = t("Снимка от интернет", "Photo from the web")
    val linkHint = t("Линк към снимка или страница", "Link to a photo or a page")
    val paste = t("Постави", "Paste")
    val open = t("Отвори", "Open")
    val socialNote = t(
        "Facebook, Instagram, Messenger, WhatsApp, Viber и X изтриват GPS, камерата и датата при качване. Пълни метаданни има в директни линкове към файлове, Google Drive, Dropbox, Flickr (оригинал) и сайтове.",
        "Facebook, Instagram, Messenger, WhatsApp, Viber and X remove GPS, camera and date on upload. Full metadata survives in direct file links, Google Drive, Dropbox, Flickr (original) and websites.",
    )
    val noImage = t("Не намерих снимка на този линк (може да иска вход).", "No photo found at this link (it may need a login).")
    val tooBig = t("Файлът е по-голям от 60 MB.", "The file is larger than 60 MB.")
    val iptcReadOnly = t(
        "IPTC полетата само се показват. Изтриват се с „Изтрий всички метаданни“.",
        "IPTC fields are shown only. They are removed with \"Remove all metadata\".",
    )
    val fbmd = t(
        "Код, който Facebook добавя при качване (FBMD). Не съдържа лични данни, но издава, че снимката е минала през Facebook.",
        "A code Facebook adds on upload (FBMD). It holds no personal data, but shows the photo went through Facebook.",
    )
    val emptyTitle = t("Метаданни на снимки", "Photo metadata")
    val emptyBody = t(
        "Избери една или повече снимки, за да видиш, промениш или изтриеш метаданните им: дата, камера, GPS, автор и др.",
        "Pick one or more photos to see, change or remove their metadata: date, camera, GPS, author and more.",
    )
    val emptyShare = t(
        "Можеш и да споделиш снимки към Metabot от галерията.",
        "You can also share photos to Metabot from your gallery.",
    )
    fun stripAll(n: Int) = t("Изчисти всички ($n)", "Clean all ($n)")
    val strip = t("Изтрий всички метаданни", "Remove all metadata")
    val removeGps = t("Махни GPS", "Remove GPS")
    val exportJson = t("Експорт JSON", "Export JSON")
    val copy = t("Копирай", "Copy")
    val share = t("Сподели", "Share")
    val settings = t("Настройки", "Settings")
    val actions = t("Действия", "Actions")
    val asCopy = t("Като копие", "As a copy")
    val overwrite = t("Върху оригинала", "Overwrite")
    val keepOrientation = t("Запази завъртането", "Keep orientation")
    fun saveEdits(n: Int) = t("Запази промените ($n)", "Save changes ($n)")
    val discard = t("Откажи", "Discard")
    val addField = t("+ Добави поле", "+ Add field")
    val noMeta = t("Няма метаданни", "No metadata")
    val location = t("Местоположение", "Location")
    val map = t("Карта", "Map")
    val newLocation = t("ново", "new")
    val edited = t("променено", "edited")
    val deleted = t("изтрито", "deleted")
    val removeFromList = t("Махни от списъка", "Remove from list")
    val working = t("Работя…", "Working…")

    // Dialogs
    val value = t("Стойност", "Value")
    val save = t("Запази", "Save")
    val delete = t("Изтрий полето", "Delete field")
    val cancel = t("Отказ", "Cancel")
    val now = t("Сега", "Now")
    val readOnly = t("Само за четене – може само да се изтрие.", "Read only – it can only be deleted.")
    val structural = t("Описва самото изображение – не се променя.", "Describes the image itself – cannot be changed.")
    val dateHint = "yyyy:MM:dd HH:mm:ss"
    val badDate = t("Формат: yyyy:MM:dd HH:mm:ss", "Format: yyyy:MM:dd HH:mm:ss")
    val latitude = t("Ширина (напр. 42.6977)", "Latitude (e.g. 42.6977)")
    val longitude = t("Дължина (напр. 23.3219)", "Longitude (e.g. 23.3219)")
    val badLocation = t("Невалидни координати", "Invalid coordinates")
    val removeLocation = t("Махни местоположението", "Remove location")

    // Messages
    fun savedCopy(name: String) = t("Запазено в Pictures/Metabot: $name", "Saved to Pictures/Metabot: $name")
    val overwritten = t("Оригиналът е презаписан", "Original overwritten")
    val converted = t(
        "Този формат не може да се записва – запазено като JPEG копие",
        "This format cannot be written – saved as a JPEG copy",
    )
    val overwriteFailed = t(
        "Оригиналът не може да се презапише – запазено като копие",
        "The original cannot be overwritten – saved as a copy",
    )
    fun cleaned(ok: Int, total: Int) = t("Изчистени: $ok от $total (Pictures/Metabot)", "Cleaned: $ok of $total (Pictures/Metabot)")
    fun cleanedInPlace(ok: Int, total: Int) = t("Изчистени: $ok от $total", "Cleaned: $ok of $total")
    val copied = t("Копирано", "Copied")
    val exported = t("Експортирано", "Exported")
    fun error(e: String) = t("Грешка: $e", "Error: $e")

    fun group(g: Group) = when (g) {
        Group.CAMERA -> t("Камера", "Camera")
        Group.DATE -> t("Дата и час", "Date & time")
        Group.GPS -> "GPS"
        Group.AUTHOR -> t("Автор и описание", "Author & description")
        Group.IPTC -> "IPTC"
        Group.IMAGE -> t("Изображение", "Image")
        Group.OTHER -> t("Други", "Other")
    }

    fun tagName(tag: String): String = if (!bulgarian) tag else names[tag]?.let { "$it · $tag" } ?: tag

    private val names = mapOf(
        "Make" to "Производител", "Model" to "Модел", "Artist" to "Автор", "Copyright" to "Авторско право",
        "ImageDescription" to "Описание", "UserComment" to "Коментар", "Software" to "Софтуер",
        "DateTime" to "Дата на промяна", "DateTimeOriginal" to "Дата на снимане", "DateTimeDigitized" to "Дата на цифровизиране",
        "Orientation" to "Завъртане", "LensModel" to "Обектив", "FNumber" to "Бленда", "ExposureTime" to "Експонация",
        "PhotographicSensitivity" to "ISO", "FocalLength" to "Фокусно разстояние", "Flash" to "Светкавица",
        "GPSLatitude" to "Ширина", "GPSLongitude" to "Дължина", "GPSAltitude" to "Надморска височина",
        "ImageUniqueID" to "Уникален ID", "BodySerialNumber" to "Сериен номер", "CameraOwnerName" to "Собственик",
    )

    /** Fields offered under "Add field". */
    val addable = listOf(
        "Artist", "Copyright", "ImageDescription", "UserComment", "Make", "Model", "Software",
        "DateTimeOriginal", "DateTime", "DateTimeDigitized",
    )
}
