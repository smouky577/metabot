# Metabot

Android приложение за метаданните на снимки: показва ги, променя ги и ги изтрива.

## Какво прави
- **Показва** всички EXIF данни: камера, обектив, дата и час, GPS, автор, софтуер, XMP и др., подредени по групи. Показва и IPTC полетата (автор, град, ключови думи, надпис), включително кода, който Facebook добавя.
- **Отваря снимки от интернет**: поставяш линк към снимка или страница и приложението сваля снимката. От страница взема снимката, която страницата показва (og:image). Можеш и да споделиш линк към Metabot.
- **Променя** всяко поле с докосване: дата (с бутон „Сега“), автор, авторско право, описание, производител, модел и др. Може да добави ново поле или да смени местоположението (ширина и дължина).
- **Изтрива** всички метаданни с един бутон или само GPS. Може да изчисти наведнъж всички избрани снимки.
- **Извлича** метаданните в JSON файл или ги копира като текст.
- Показва мястото на снимката на карта.
- Можеш да споделиш снимки към Metabot направо от галерията, а изчистените да ги споделиш нататък.
- Български и английски (флагчето горе вдясно).

## Как записва
- **Като копие** (по подразбиране): новият файл отива в `Pictures/Metabot`, оригиналът не се пипа.
- **Върху оригинала**: презаписва избрания файл, ако системата позволява. Ако не позволява, прави копие.
- „Запази завъртането“ оставя само полето за ориентация, за да не се обърне снимката.

## Формати
- JPEG, PNG и WebP се изчистват без загуба на качество: сваля се само метаданната, картината остава същата. Цветовият профил се пази.
- HEIC/HEIF и AVIF не могат да се записват директно, затова се записват като JPEG копие.

## Снимки от социални мрежи
Facebook, Instagram, Messenger, WhatsApp, Viber и X изтриват GPS, камерата и датата при качване, затова там почти няма какво да се види. Пълни метаданни има в директни линкове към файлове, Google Drive, Dropbox, Flickr (оригинал) и обикновени сайтове.

## Изисквания
Android 10 или по-нов. Интернет се ползва само за „От линк“. Не иска специални разрешения.

---

# Metabot

An Android app for photo metadata: it shows it, changes it and removes it.

## What it does
- **Shows** all EXIF data: camera, lens, date and time, GPS, author, software, XMP and more, sorted into groups. It also shows IPTC fields (author, city, keywords, caption), including the code Facebook adds.
- **Opens photos from the web**: paste a link to a photo or a page and the app downloads the photo. From a page it takes the photo the page shows (og:image). You can also share a link to Metabot.
- **Changes** any field with a tap: date (with a "Now" button), author, copyright, description, make, model and more. It can add a new field or change the location (latitude and longitude).
- **Removes** all metadata with one button, or only the GPS. It can clean all picked photos at once.
- **Extracts** the metadata to a JSON file or copies it as text.
- Shows where the photo was taken on a map.
- You can share photos to Metabot straight from your gallery and share the cleaned ones onward.
- Bulgarian and English (the flag at the top right).

## How it saves
- **As a copy** (default): the new file goes to `Pictures/Metabot`, the original is not touched.
- **Overwrite**: writes over the picked file if the system allows it. If not, it makes a copy.
- "Keep orientation" keeps only the orientation field, so the photo does not turn sideways.

## Formats
- JPEG, PNG and WebP are cleaned without any quality loss: only the metadata is removed, the picture stays the same. The colour profile is kept.
- HEIC/HEIF and AVIF cannot be written directly, so they are saved as a JPEG copy.

## Photos from social networks
Facebook, Instagram, Messenger, WhatsApp, Viber and X remove GPS, camera and date on upload, so there is little to see there. Full metadata survives in direct file links, Google Drive, Dropbox, Flickr (original) and ordinary websites.

## Requirements
Android 10 or newer. Internet is used only for "From link". No special permissions.
