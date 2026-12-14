package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.Count;

final class RussianCatalog {
    private RussianCatalog() {}

    static void load(ReaderLanguage language) {
        language.message("Review matches", "Проверить совпадения");
        language.message("OK", "ОК");
        language.message("Done", "Готово");
        language.message("Check availability", "Проверить доступность");
        language.message("Bookmarks", "Закладки");
        language.message("Needs review", "Требуется проверка");
        language.message("Unavailable", "Недоступно");
        language.message("Available", "Доступно");
        language.message("Status", "Статус");
        language.message("Clear status", "Сбросить статус");
        language.message("No selection shows all statuses.", "Если ничего не выбрано, показаны все статусы.");
        language.message("Continue reading", "Продолжить чтение");
        language.message("Clear reading position", "Сбросить позицию чтения");
        language.message("Clear reading position?", "Сбросить позицию чтения?");
        language.message("Clear", "Сбросить");
        language.message("Remove %1$s from Continue reading in this library. Bookmarks and downloads will stay on this phone.",
            "Удалить «%1$s» из раздела «Продолжить чтение» в этой библиотеке. Закладки и загрузки останутся на телефоне.");
        language.message("Couldn’t clear reading position.", "Не удалось сбросить позицию чтения.");
        language.message("Article updated", "Статья обновлена");
        language.message("We couldn’t find your passage in the updated article. Start at the beginning?",
            "В обновлённой статье не удалось найти место, где вы остановились. Начать сначала?");
        language.message("Start at beginning", "Начать сначала");
        language.message("You’re offline", "Вы не в сети");
        language.message("Edition unavailable", "Издание недоступно");
        language.message("This article isn’t on this phone. Reconnect to your library to continue. Your position is saved.",
            "Этой статьи нет на телефоне. Чтобы продолжить чтение, снова подключитесь к библиотеке. Позиция чтения сохранена.");
        language.message("This edition of %1$s is unavailable in your library. Your position is saved.",
            "Это издание «%1$s» недоступно в вашей библиотеке. Позиция чтения сохранена.");
        language.message("Uninstalling Nomadus deletes articles and videos downloaded in this app.",
            "При удалении Nomadus с телефона будут удалены статьи и видео, скачанные в приложении.");
        language.message("Download article?", "Скачать статью?");
        language.message("Download video?", "Скачать видео?");
        language.message("Download", "Скачать");
        language.message("Download for offline watching", "Скачать для просмотра без сети");
        language.message("Remove download?", "Удалить загрузку?");
        language.message("Remove", "Удалить");
        language.message("Downloading video", "Скачивание видео");
        language.message("Download interrupted", "Загрузка прервана");
        language.message("Not enough space", "Недостаточно места");
        language.message("Saving captions…", "Сохранение субтитров…");
        language.message("Size unavailable", "Размер неизвестен");
        language.message("Checking size…", "Проверка размера…");
        language.message("Video without captions", "Видео без субтитров");
        language.message("Watch offline in Videos → Downloads.", "Смотрите без сети в разделе «Видео → Загрузки».");
        language.message("Check your connection and try again.", "Проверьте подключение и повторите попытку.");
        language.message("Captions", "Субтитры");
        language.message("Some caption tracks are unavailable. This video can’t be downloaded.",
            "Некоторые дорожки субтитров недоступны. Скачать это видео нельзя.");
        language.message("No downloads yet. Open an article’s or video’s menu to download it.",
            "Загрузок пока нет. Чтобы скачать статью или видео, откройте меню статьи или видео.");
        language.message("Captions unavailable.", "Субтитры недоступны.");
        language.message("Off", "Выкл.");
        language.message("Save video", "Сохранить видео");
        language.message("Video options", "Параметры видео");
        language.message("Cancel download", "Отменить загрузку");
        language.message("Back to Downloads", "Назад к загрузкам");
        language.message("No downloads yet. Open a video’s menu to download it.",
            "Загрузок пока нет. Чтобы скачать видео, откройте его меню.");
        language.message("Connect to NOMAD to search for videos.", "Для поиска видео подключитесь к NOMAD.");
        language.message("Creator", "Автор");
        language.message("Finish the current download first.", "Сначала завершите текущую загрузку.");
        language.message("All saved", "Всё сохранённое");
        language.message("Downloads", "Загрузки");
        language.message("On this phone", "На этом телефоне");
        language.message("Server version", "Версия на сервере");
        language.message("Download for offline reading", "Скачать для чтения без сети");
        language.message("Read server version", "Читать версию с сервера");
        language.message("Read downloaded copy", "Читать скачанную копию");
        language.message("Update download", "Обновить загрузку");
        language.message("Remove download", "Удалить загрузку");
        language.message("Downloading article", "Скачивание статьи");
        language.message("Updating download", "Обновление загрузки");
        language.message("Update available", "Доступно обновление");
        language.message("New edition on server", "Новое издание на сервере");
        language.message("Update", "Обновить");
        language.message("View", "Открыть");
        language.message("Dismiss", "Скрыть");
        language.message("Retry", "Повторить");
        language.message("Update failed", "Не удалось обновить");
        language.message("Download failed", "Не удалось скачать");
        language.message("Your copy is still available.", "Ваша копия по-прежнему доступна.");
        language.message("Couldn’t remove download.", "Не удалось удалить загрузку.");
        language.message("No downloads yet. Open an article’s menu to download it.",
            "Загрузок пока нет. Чтобы скачать статью, откройте её меню.");
        language.message("Multiple languages", "Несколько языков");
        language.message("Without pictures", "Без изображений");
        language.message("Wikipedia", "Википедия");
        language.message("Czech", "Чешский");
        language.message("Search health and medicine", "Поиск по разделу «Здоровье и медицина»");
        language.message("Search all videos", "Поиск по всем видео");
        language.message("Search books and guides", "Поиск по книгам и руководствам");
        language.message("Search all collections", "Поиск по всем коллекциям");
        language.message("Search entire library", "Поиск по всей библиотеке");
        language.message("Find a source", "Найти источник");
        language.message("No matching sources.", "Нет подходящих источников.");
        language.message("Clear selection", "Снять выделение");
        language.message("No selection shows all subjects.", "Если ничего не выбрано, показаны все темы.");
        language.message("Couldn’t search this section.", "Не удалось выполнить поиск в разделе.");
        language.message("Search all editions", "Поиск по всем изданиям");
        language.message("Selection of 100 articles", "Подборка из 100 статей");
        language.message("Medical encyclopedia", "Медицинская энциклопедия");
        language.message("No selection shows all sources.", "Если ничего не выбрано, показаны все источники.");
        language.message("Showing all sources.", "Показаны все источники.");
        language.message("Couldn’t load the Wikipedia editions.", "Не удалось загрузить издания Википедии.");
        language.message("This edition is no longer available.", "Это издание больше недоступно.");
        language.message("Couldn’t search this edition.", "Не удалось выполнить поиск в этом издании.");
        language.message("No Wikipedia editions are installed.", "Нет установленных изданий Википедии.");
        language.message("Try loading editions again", "Загрузить издания ещё раз");
        language.message("Try aspirin", "Поиск: «aspirin»");
        language.message("Try bottled water", "Попробуйте «bottled water»");
        language.message("Try voda", "Попробуйте «voda»");
        language.message("Full edition", "Полное издание");
        language.message("English", "Английский");
        language.message("Books & guides", "Книги и руководства");
        language.message("Cooking, repairs and learning", "Кулинария, ремонт и обучение");
        language.message("Cooking", "Кулинария");
        language.message("Recipes and kitchen skills", "Рецепты и кулинарные приёмы");
        language.message("Home repair", "Домашний ремонт");
        language.message("Fix things around the house", "Как починить вещи в доме");
        language.message("Water & outdoors", "Вода и отдых на природе");
        language.message("Water, trails and camping", "Вода, походы и кемпинг");
        language.message("Learning", "Обучение");
        language.message("Books, courses and lessons", "Книги, курсы и уроки");
        language.message("Technology", "Технологии");
        language.message("Computing and electronics", "Компьютеры и электроника");
        language.message("More reference books", "Другие справочники");
        language.message("Other books and guides", "Другие книги и руководства");
        language.message("Video collections", "Видеоколлекции");
        language.message("Talks and how-to videos", "Выступления и видеоинструкции");
        language.message("All collections", "Все коллекции");
        language.message("Browse every collection in the library", "Просмотреть все коллекции библиотеки");
        language.message("Try hinge", "Попробуйте «hinge»");
        language.message("Try water", "Попробуйте «water»");
        language.message("Search", "Поиск");
        language.message("Step-by-step repair guides for everyday devices",
            "Пошаговые инструкции по ремонту повседневной техники");
        language.message("Questions and answers about home improvement", "Вопросы и ответы о ремонте дома");
        language.message("Advice for woodworkers", "Советы по работе с деревом");
        language.message("Vehicle repair and maintenance questions", "Вопросы о ремонте и обслуживании автомобилей");
        language.message("Water collection and purification", "Сбор и очистка воды");
        language.message("Open courses and learning resources", "Открытые курсы и учебные материалы");
        language.message("The offline encyclopedia", "Энциклопедия для чтения без сети");
        language.message("A selection of 100 Wikipedia articles", "Подборка из 100 статей Википедии");
        language.message("Short animated lessons", "Короткие анимационные уроки");
        language.message("Talks from TED conferences", "Выступления на конференциях TED");
        language.message("Practical videos about emergency preparedness",
            "Практические видео о подготовке к чрезвычайным ситуациям");
        language.message("Location is unavailable. Check that location is on and try again.",
            "Местоположение недоступно. Убедитесь, что определение местоположения включено, и повторите попытку.");
        language.message("The phone could not find your location in time. Try again with a clearer view of the sky.",
            "Телефон не успел определить ваше местоположение. Повторите попытку под открытым небом.");
        language.message("Use your phone’s location to center this map once.",
            "Один раз отцентрировать карту по местоположению телефона.");
        language.message("Location lookup stopped.", "Определение местоположения остановлено.");
        language.message("Location access is off. You can allow it in Android Settings under Apps → Nomadus → Permissions.",
            "Доступ к местоположению отключён. Разрешите его в настройках Android в разделе «Приложения → Nomadus → Разрешения».");
        language.message("Explore maps", "Обзор карт");
        language.message("Back to Settings", "Назад к настройкам");
        language.message("Back to Connection", "Назад к подключению");
        language.message("Back to Saved places", "Назад к сохранённым местам");
        language.message("Back to Maps", "Назад к картам");
        language.message("Saved places", "Сохранённые места");
        language.message("Offline map", "Офлайн-карта");
        language.message("Maps", "Карты");
        language.message("Back to Home", "На главный экран");
        language.message("See the whole world", "Посмотреть весь мир");
        language.message("Regional map", "Карта региона");
        language.message("No maps are available from this library.", "В этой библиотеке нет доступных карт.");
        language.message("World overview and regional maps", "Обзорная карта мира и карты регионов");
        language.message("Your personal address book", "Ваша адресная книга");
        language.message("Saved places could not be read on this device.",
            "Не удалось прочитать сохранённые места на этом устройстве.");
        language.message("No saved places. Save a spot from a map to find it here.",
            "Сохранённых мест нет. Сохраните место на карте, и оно появится здесь.");
        language.message("Opening map…", "Открытие карты…");
        language.message("Zoom in", "Приблизить");
        language.message("Zoom out", "Отдалить");
        language.message("Map", "Карта");
        language.message("Saved", "Сохранённое");
        language.message("Place saved", "Место сохранено");
        language.message("Map options", "Параметры карты");
        language.message("Collapse map search", "Свернуть поиск по карте");
        language.message("Place or lat, lon", "Место или широта, долгота");
        language.message("Place or coordinates", "Место или координаты");
        language.message("Search this map", "Поиск по этой карте");
        language.message("Expand map search", "Развернуть поиск по карте");
        language.message("Map moved. Search again to find places in this view.",
            "Карта смещена. Повторите поиск, чтобы найти места в видимой области.");
        language.message("Cancel", "Отмена");
        language.message("Close", "Закрыть");
        language.message("Drop a pin", "Поставить метку");
        language.message("Tap a spot, or move the map and use its center.",
            "Коснитесь нужного места или сдвиньте карту и выберите её центр.");
        language.message("Use map center", "Использовать центр карты");
        language.message("My location", "Моё местоположение");
        language.message("Map options ⌄", "Параметры карты ⌄");
        language.message("Map options ⌃", "Параметры карты ⌃");
        language.message("Expanded", "Развёрнуто");
        language.message("Collapsed", "Свёрнуто");
        language.message("Save", "Сохранить");
        language.message("Center pin", "Центрировать метку");
        language.message("pin", "метка");
        language.message("map center", "центр карты");
        language.message("Map coordinates", "Координаты на карте");
        language.message("Coordinates copied", "Координаты скопированы");
        language.message("Finding your location…", "Определение местоположения…");
        language.message("Show my location", "Показать моё местоположение");
        language.message("Try again", "Попробовать снова");
        language.message("Your location is outside the area shown by this map.",
            "Вы находитесь за пределами этой карты.");
        language.message("Save place", "Сохранить место");
        language.message("Place name", "Название места");
        language.message("Enter a place name.", "Введите название места.");
        language.message("Could not save this place on this device. Try again.",
            "Не удалось сохранить место на устройстве. Повторите попытку.");
        language.message("Map unavailable", "Карта недоступна");
        language.message("Some map data could not be loaded.", "Не удалось загрузить часть данных карты.");
        language.message("Choose a spot within this map.", "Выберите место в пределах этой карты.");
        language.message("The map viewer could not display this map. Try opening it again.",
            "Не удалось отобразить карту. Попробуйте открыть её снова.");
        language.message("The map is still unavailable. Check your NOMAD connection and try again.",
            "Карта по-прежнему недоступна. Проверьте подключение к NOMAD и повторите попытку.");
        language.message("Check your connection to the NOMAD server, then try again.",
            "Проверьте подключение к серверу NOMAD и повторите попытку.");
        language.message("A browser is needed to open the map credits.",
            "Для просмотра сведений об авторах карты нужен браузер.");
        language.message("On this map", "На этой карте");
        language.message("Search places in view, saved places, or latitude, longitude.",
            "Ищите места на экране или среди сохранённых мест либо введите широту и долготу.");
        language.message("Check the values and enter latitude, longitude.",
            "Проверьте значения и введите широту и долготу через запятую.");
        language.message("Go to coordinates", "Перейти к координатам");
        language.message("Selected coordinates", "Выбранные координаты");
        language.message("Those coordinates are outside this map’s coverage.", "Эти координаты за пределами карты.");
        language.message("Showing the first 50 matches. Type to narrow the results.",
            "Показаны первые 50 совпадений. Продолжайте ввод, чтобы уточнить поиск.");
        language.message("Finding places in this view…", "Поиск мест в видимой области…");
        language.message("No matching places in this view. Pan and search again, or try a saved name or coordinates.",
            "В видимой области совпадений нет. Сдвиньте карту и повторите поиск либо введите сохранённое название или координаты.");
        language.message("Back", "Назад");
        language.message("Bookmark article", "Добавить статью в закладки");
        language.message("Article options", "Параметры статьи");
        language.message("This page is unavailable.", "Эта страница недоступна.");
        language.message("Remove bookmark", "Удалить закладку");
        language.message("Bookmarked", "В закладках");
        language.message("Save article", "Сохранить статью");
        language.message("Couldn’t update Saved articles.", "Не удалось обновить сохранённые статьи.");
        language.message("Bookmark removed", "Закладка удалена");
        language.message("Added to Saved articles", "Добавлено в сохранённые статьи");
        language.message("Back to matching labels", "Назад к подходящим инструкциям");
        language.message("Back to search results", "Назад к результатам поиска");
        language.message("Opening label…", "Открытие инструкции…");
        language.message("Label no longer available", "Инструкция больше недоступна");
        language.message("Label couldn’t be read", "Не удалось прочитать инструкцию");
        language.message("This library no longer has the selected label.",
            "В этой библиотеке больше нет выбранной инструкции.");
        language.message("The library returned a response Nomadus couldn’t read.",
            "Nomadus не удалось прочитать ответ библиотеки.");
        language.message("Product NDC", "Код препарата NDC");
        language.message("Label date", "Дата инструкции");
        language.message("Route", "Путь введения");
        language.message("Product type", "Тип препарата");
        language.message("Read boxed warning", "Прочитать предупреждение в рамке");
        language.message("Read warnings", "Прочитать предупреждения");
        language.message("The source label has no text sections.", "В исходной инструкции нет текстовых разделов.");
        language.message("Source", "Источник");
        language.message("U.S. Food & Drug Administration drug labeling via openFDA",
            "Инструкции к препаратам от Управления по контролю за продуктами и лекарствами США через openFDA");
        language.message("Label set ID", "Идентификатор набора инструкций");
        language.message("SPL ID", "Идентификатор SPL");
        language.message("Version", "Версия");
        language.message("Last refreshed by NOMAD", "Последнее обновление в NOMAD");
        language.message("Medicine", "Лекарство");
        language.message("Your articles, videos, places and medicine labels",
            "Ваши статьи, видео, места и инструкции к лекарствам");
        language.message("Save medicine label", "Сохранить инструкцию к лекарству");
        language.message("Couldn’t read Saved medicine labels.",
            "Не удалось прочитать сохранённые инструкции к лекарствам.");
        language.message("Couldn’t reach this library. Reconnect and try again.",
            "Библиотека недоступна. Подключитесь заново и повторите попытку.");
        language.message("This library now returns a different label. Your saved label couldn’t be opened.",
            "Теперь библиотека возвращает другую инструкцию. Открыть сохранённую инструкцию не удалось.");
        language.message("Nothing saved here yet. Bookmark an article, video or medicine label, or save a place on the map.",
            "Здесь пока ничего нет. Добавьте статью, видео или инструкцию к лекарству в закладки либо сохраните место на карте.");
        language.message("Medicine label", "Инструкция к лекарству");
        language.message("Back to library", "Назад в библиотеку");
        language.message("Back to Health & medicine", "Назад в раздел «Здоровье и медицина»");
        language.message("Compare medicines", "Сравнить лекарства");
        language.message("View two medicine labels by topic", "Просмотр двух инструкций по темам");
        language.message("Compare published label information. This does not check whether the medicines are safe to take together.",
            "Сравните опубликованные инструкции. Безопасность совместного приёма лекарств при этом не проверяется.");
        language.message("Choose a medicine", "Выберите лекарство");
        language.message("Choose another medicine", "Выберите другое лекарство");
        language.message("Back to comparison", "Назад к сравнению");
        language.message("No medicines match that name.", "Лекарств с таким названием нет.");
        language.message("Already selected", "Уже выбрано");
        language.message("Change", "Изменить");
        language.message("Compare by topic", "Сравнить по темам");
        language.message("Medicine details", "Сведения о лекарстве");
        language.message("Uses", "Показания");
        language.message("Dosage and administration", "Способ применения и дозы");
        language.message("Drug interactions", "Взаимодействие с лекарствами");
        language.message("Generic name", "Непатентованное название");
        language.message("Manufacturer", "Производитель");
        language.message("When using", "При применении");
        language.message("Stop use", "Прекращение применения");
        language.message("Could not load the label text.", "Не удалось загрузить текст инструкции.");
        language.message("This section is missing from the source label.", "В исходной инструкции нет этого раздела.");
        language.message("Not listed", "Не указано");
        language.message("Show both", "Показать оба");
        language.message("Back to Medicines", "Назад к лекарствам");
        language.message("Back to situations", "Назад к ситуациям");
        language.message("Medicines", "Лекарства");
        language.message("Find and read medicine labels", "Поиск и чтение инструкций к лекарствам");
        language.message("Search by name", "Поиск по названию");
        language.message("Look up a brand or generic name", "Поиск по торговому или непатентованному названию");
        language.message("Browse by situation", "Поиск по ситуации");
        language.message("Choose a topic to find matching labels", "Выберите тему для поиска подходящих инструкций");
        language.message("Matches from label text.", "Совпадения в тексте инструкций.");
        language.message("Health & medicine", "Здоровье и медицина");
        language.message("Brand or generic name", "Торговое или непатентованное название");
        language.message("More medicine labels", "Ещё инструкции к лекарствам");
        language.message("Enter a brand or generic name.", "Введите торговое или непатентованное название.");
        language.message("Enter 200 characters or fewer.", "Введите не более 200 символов.");
        language.message("No medicine labels match that name.", "Инструкций с таким названием нет.");
        language.message("Loading…", "Загрузка…");
        language.message("Retrying…", "Повторная попытка…");
        language.message("Loading situations…", "Загрузка ситуаций…");
        language.message("Situations unavailable", "Ситуации недоступны");
        language.message("Try to load the situations from this library again.",
            "Попробуйте снова загрузить ситуации из этой библиотеки.");
        language.message("This library has no situations to browse.", "В этой библиотеке нет ситуаций для просмотра.");
        language.message("Loading matching labels…", "Загрузка подходящих инструкций…");
        language.message("Situation no longer available", "Ситуация больше недоступна");
        language.message("Go back to choose another situation.", "Вернитесь и выберите другую ситуацию.");
        language.message("No matching labels. Choose another situation to continue browsing.",
            "Подходящих инструкций нет. Выберите другую ситуацию.");
        language.message("Matching labels unavailable", "Подходящие инструкции недоступны");
        language.message("Try to load the matching labels from this library again.",
            "Попробуйте снова загрузить подходящие инструкции из этой библиотеки.");
        language.message("Enter your NOMAD server address.", "Введите адрес сервера NOMAD.");
        language.message("Check the address. Try a server name or an address like 10.0.0.8:8080.",
            "Проверьте адрес. Введите имя сервера или адрес вида 10.0.0.8:8080.");
        language.message("Allow local network access to open this library.",
            "Чтобы открыть библиотеку, разрешите доступ к локальной сети.");
        language.message("Local network access is off. Allow Nearby devices for Nomadus, then reconnect.",
            "Доступ к локальной сети отключён. Разрешите Nomadus доступ к устройствам поблизости и подключитесь заново.");
        language.message("Connecting…", "Подключение…");
        language.message("Your library is open.", "Ваша библиотека открыта.");
        language.message("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.",
            "Не удалось связаться с NOMAD. Проверьте адрес, подключитесь к сети Wi-Fi NOMAD и повторите попытку.");
        language.message("Connect", "Подключиться");
        language.message("More options", "Другие параметры");
        language.message("Connection", "Подключение");
        language.message("Theme", "Тема");
        language.message("‹  Back to library", "‹  Назад в библиотеку");
        language.message("Open your library", "Открыть библиотеку");
        language.message("Join the same Wi-Fi as NOMAD.", "Подключитесь к той же сети Wi-Fi, что и NOMAD.");
        language.message("Server address", "Адрес сервера");
        language.message("Open Android Settings", "Открыть настройки Android");
        language.message("Where do I find the address?", "Где найти адрес?");
        language.message("Ask the person who set up NOMAD for its local web address. You can paste the full address here.",
            "Узнайте локальный веб-адрес у того, кто настроил NOMAD. Сюда можно вставить адрес целиком.");
        language.message("Search your library", "Поиск по библиотеке");
        language.message("Explore the library", "Обзор библиотеки");
        language.message("Your articles, videos and places", "Ваши статьи, видео и места");
        language.message("Offline encyclopedia", "Офлайн-энциклопедия");
        language.message("World and regional maps", "Карты мира и регионов");
        language.message("Videos", "Видео");
        language.message("Health guides and medicine information", "Справочники по здоровью и сведения о лекарствах");
        language.message("No collections are available yet.", "Пока нет доступных коллекций.");
        language.message("All", "Все");
        language.message("Articles", "Статьи");
        language.message("Places", "Места");
        language.message("Saved articles", "Сохранённые статьи");
        language.message("Filter", "Фильтр");
        language.message("Add bookmark", "Добавить закладку");
        language.message("Search Saved", "Поиск в сохранённом");
        language.message("Couldn’t read Saved articles.", "Не удалось прочитать сохранённые статьи.");
        language.message("Couldn’t read Saved videos.", "Не удалось прочитать сохранённые видео.");
        language.message("Couldn’t read Saved places.", "Не удалось прочитать сохранённые места.");
        language.message("Search saved items", "Поиск по сохранённым элементам");
        language.message("Search cleared.", "Поиск очищен.");
        language.message("Search applied.", "Поиск выполнен.");
        language.message("Type", "Тип");
        language.message("Library category", "Категория библиотеки");
        language.message("Uncategorized", "Без категории");
        language.message("No selection shows all types.", "Если ничего не выбрано, показаны все типы.");
        language.message("Showing every type.", "Показаны все типы.");
        language.message("No matching saved items.", "Среди сохранённых элементов совпадений нет.");
        language.message("Nothing saved here yet. Bookmark an article or video, or save a place on the map.",
            "Здесь пока ничего нет. Добавьте статью или видео в закладки либо сохраните место на карте.");
        language.message("Clear filters", "Сбросить фильтры");
        language.message("Filters cleared.", "Фильтры сброшены.");
        language.message("Remove from Saved", "Удалить из сохранённого");
        language.message("This collection is unavailable.", "Эта коллекция недоступна.");
        language.message("Couldn’t update Saved. Try again.", "Не удалось обновить сохранённое. Повторите попытку.");
        language.message("No saved articles. Use the bookmark in an article’s toolbar to save it.",
            "Сохранённых статей нет. Нажмите значок закладки на панели инструментов статьи, чтобы сохранить её.");
        language.message("Nothing saved here yet.", "Здесь пока ничего нет.");
        language.message("Item removed", "Элемент удалён");
        language.message("Undo", "Отменить");
        language.message("Saved videos", "Сохранённые видео");
        language.message("Close selection", "Выйти из режима выбора");
        language.message("Remove selected videos", "Удалить выбранные видео");
        language.message("Select items", "Выбрать элементы");
        language.message("Back to results", "Назад к результатам");
        language.message("Back to Videos", "Назад к видео");
        language.message("Use the bookmark in a video’s toolbar to save it here.",
            "Нажмите значок закладки на панели инструментов видео, чтобы сохранить его здесь.");
        language.message("Saved videos could not be read on this device.",
            "Не удалось прочитать сохранённые видео на этом устройстве.");
        language.message("Couldn’t remove the selected bookmarks. Try again.",
            "Не удалось удалить выбранные закладки. Повторите попытку.");
        language.message("Couldn’t restore the bookmarks. Try again.",
            "Не удалось восстановить закладки. Повторите попытку.");
        language.message("This video’s collection is unavailable.", "Коллекция этого видео недоступна.");
        language.message("Search this collection", "Поиск по этой коллекции");
        language.message("Open collection", "Открыть коллекцию");
        language.message("No browser is available.", "Нет доступного браузера.");
        language.message("Find a collection", "Найти коллекцию");
        language.message("Filter by collection name", "Фильтр по названию коллекции");
        language.message("Try Urban Prepper", "Попробуйте «Urban Prepper»");
        language.message("Try iFixit", "Попробуйте «iFixit»");
        language.message("Clear filter", "Сбросить фильтр");
        language.message("No collections match. Try another name.",
            "Подходящих коллекций нет. Попробуйте другое название.");
        language.message("No collections are available.", "Нет доступных коллекций.");
        language.message("Narrow to a collection", "Ограничить одной коллекцией");
        language.message("Enter a search term.", "Введите поисковый запрос.");
        language.message("Enter a word or choose a topic below.", "Введите слово или выберите тему ниже.");
        language.message("Couldn’t search videos.", "Не удалось выполнить поиск видео.");
        language.message("Still couldn’t search videos.", "Поиск видео снова не удался.");
        language.message("No matches in the sources that responded.", "В ответивших источниках совпадений нет.");
        language.message("No matches. Try another search.", "Совпадений нет. Измените запрос.");
        language.message("Search results", "Результаты поиска");
        language.message("No searchable sources are available.", "Нет источников, доступных для поиска.");
        language.message("Try medicine labels again", "Повторить поиск инструкций");
        language.message("Unavailable collections", "Недоступные коллекции");
        language.message("More results", "Ещё результаты");
        language.message("Retry unavailable collection", "Повторить поиск в недоступной коллекции");
        language.message("Retry unavailable collections", "Повторить поиск в недоступных коллекциях");
        language.message("This screen is planned for a later native development build.",
            "Этот экран запланирован для одной из следующих тестовых сборок нативного приложения.");
        language.message("Unmute", "Включить звук");
        language.message("Mute", "Выключить звук");
        language.message("Fullscreen", "На весь экран");
        language.message("Playback position", "Позиция воспроизведения");
        language.message("Opening video…", "Открытие видео…");
        language.message("Video unavailable. Check your connection to NOMAD.",
            "Видео недоступно. Проверьте подключение к NOMAD.");
        language.message("Back to Saved", "Назад в сохранённое");
        language.message("Back to Saved videos", "Назад к сохранённым видео");
        language.message("Bookmark video", "Добавить видео в закладки");
        language.message("Couldn’t read Saved videos. Try again.",
            "Не удалось прочитать сохранённые видео. Повторите попытку.");
        language.message("Added to Saved videos", "Добавлено в сохранённые видео");
        language.message("Couldn’t update Saved videos. Try again.",
            "Не удалось обновить сохранённые видео. Повторите попытку.");
        language.message("Exit fullscreen", "Выйти из полноэкранного режима");
        language.message("Medicine label search is unavailable.", "Поиск инструкций к лекарствам недоступен.");
        language.message("Health guides are unavailable.", "Справочники по здоровью недоступны.");
        language.message("The collection catalog is unavailable.", "Каталог коллекций недоступен.");
        language.message("Maps are unavailable.", "Карты недоступны.");
        language.message("Some maps are unavailable.", "Некоторые карты недоступны.");
        language.message("Boxed Warning", "Предупреждение в рамке");
        language.message("Indications & Usage", "Показания к применению");
        language.message("Dosage & Administration", "Способ применения и дозы");
        language.message("Warnings", "Предупреждения");
        language.message("Drug Interactions", "Взаимодействие с лекарствами");
        language.message("Contraindications", "Противопоказания");
        language.message("When Using", "При применении");
        language.message("Stop Use", "Прекращение применения");
        language.message("Medicine labels", "Инструкции к лекарствам");
        language.message("World overview", "Обзорная карта мира");
        language.message("Article", "Статья");
        language.message("Video", "Видео");
        language.message("Saved place", "Сохранённое место");
        language.message("name, A to Z", "по названию, от А до Я");
        language.message("name, Z to A", "по названию, от Я до А");
        language.message("Newest", "Сначала новые");
        language.message("save date, newest first", "по дате сохранения, сначала новые");
        language.message("Oldest", "Сначала старые");
        language.message("save date, oldest first", "по дате сохранения, сначала старые");
        language.message("My collections", "Мои коллекции");
        language.message("Choose one to narrow Saved in this library.",
            "Выберите коллекцию, чтобы отфильтровать сохранённое в этой библиотеке.");
        language.message("Unfiled", "Без коллекции");
        language.message("Edit", "Изменить");
        language.message("Bookmarks appear here automatically until you add them to a collection.",
            "Закладки появляются здесь автоматически, пока вы не добавите их в коллекцию.");
        language.message("+ New collection", "+ Новая коллекция");
        language.message("New collection", "Новая коллекция");
        language.message("Edit collection", "Изменить коллекцию");
        language.message("Collection name", "Название коллекции");
        language.message("Delete collection", "Удалить коллекцию");
        language.message("Delete “%1$s”?", "Удалить «%1$s»?");
        language.message("Your bookmarks and downloads will stay in Saved. Other collections will stay unchanged.",
            "Закладки и загрузки останутся в сохранённом. Другие коллекции не изменятся.");
        language.message("Delete", "Удалить");
        language.message("Create", "Создать");
        language.message("Enter a collection name.", "Введите название коллекции.");
        language.message("Unfiled is automatic. Choose another name.",
            "«Без коллекции» создаётся автоматически. Выберите другое название.");
        language.message("That name is already in use.", "Это название уже используется.");
        language.message("Organize bookmark", "Выбрать коллекции для закладки");
        language.message("Remove from this collection", "Убрать из этой коллекции");
        language.message("Removed from collection. Bookmark kept.", "Удалено из коллекции. Закладка сохранена.");
        language.message("Couldn’t read collections.", "Не удалось прочитать коллекции.");
        language.message("No downloads in this view.", "В этом представлении нет загрузок.");
        language.message("No unfiled bookmarks.", "Нет закладок без коллекции.");
        language.message("No bookmarks in this collection.", "В этой коллекции нет закладок.");
        language.message("Remove from Saved?", "Удалить из сохранённого?");
        language.message("This removes the bookmark from Saved and all your collections.",
            "Закладка будет удалена из сохранённого и всех ваших коллекций.");
        language.message("This removes the bookmarks from Saved and all your collections.",
            "Закладки будут удалены из сохранённого и всех ваших коллекций.");
        language.message("The download will stay on this phone.", "Загрузка останется на телефоне.");
        language.message("Downloads will stay on this phone.", "Загрузки останутся на телефоне.");
        language.message("Bookmark removed. Download kept.", "Закладка удалена. Загрузка сохранена.");
        language.message("Collections", "Коллекции");
        language.message("Collection", "Коллекция");
        language.message("couldn't be searched", "не удалось выполнить поиск");
        language.message("These pages contained no new results. Choose More to keep looking.",
            "На этих страницах нет новых результатов. Нажмите «Ещё результаты», чтобы продолжить поиск.");
        language.message("You’ve reached the end of these results.", "Вы дошли до конца списка результатов.");
        language.message("Both collections are still unavailable.", "Обе коллекции по-прежнему недоступны.");
        language.message("The source is still unavailable.", "Источник по-прежнему недоступен.");
        language.message("Kiwix couldn’t search the collection listed here because it contains multiple languages.",
            "Kiwix не удалось выполнить поиск в указанной коллекции, так как она содержит материалы на нескольких языках.");
        language.message("More medicine labels couldn’t be loaded.",
            "Не удалось загрузить другие инструкции к лекарствам.");
        language.message("Searching…", "Поиск…");
        language.message("Library article", "Статья из библиотеки");
        language.message("full edition", "полное издание");
        language.message("without pictures", "без изображений");
        language.message("World map coverage", "Охват карты мира");
        language.message("Offline regional map", "Офлайн-карта региона");
        language.message("Published", "Опубликовано");
        language.message("Chapters", "Главы");
        language.message("Subtitle languages", "Языки субтитров");
        language.message("Video details", "Сведения о видео");
        language.message("Description", "Описание");
        language.message("Read less", "Свернуть");
        language.message("Read more", "Читать дальше");
        language.message("Help", "Справка");
        language.message("Could not load Help. Check your connection to NOMAD.",
            "Не удалось загрузить справку. Проверьте подключение к NOMAD.");
        language.message("About Nomadus", "О Nomadus");
        language.message("Version %1$s · Build\u00a0%2$d", "Версия %1$s · Сборка\u00a0%2$d");
        language.message("What’s new", "Что нового");
        language.message("Changelog", "История изменений");
        language.message("Release date unavailable", "Дата выпуска недоступна");
        language.message("No release notes are available for this build.", "Для этой сборки нет описания изменений.");
        language.message("Version unavailable", "Версия недоступна");
        language.message("Continue reading your last article from the Library.",
            "Продолжайте чтение последней статьи из библиотеки.");
        language.message("Filter saved items by library category.",
            "Фильтруйте сохранённые элементы по категории библиотеки.");
        language.message("Organize bookmarks into your own collections.",
            "Распределяйте закладки по своим коллекциям.");
        language.message("Transfer bookmarks and collections to another device.",
            "Переносите закладки и коллекции на другое устройство.");
        language.message("Nomadus is an unofficial Android app built by fans for the Project N.O.M.A.D. community. It is independent of the project team and has no official endorsement.",
            "Nomadus — неофициальное приложение для Android, созданное энтузиастами для сообщества Project N.O.M.A.D. Оно разработано независимо от команды проекта и не получило её официального одобрения.");
        language.message("Project and contact", "Проект и контакты");
        language.message("Project on GitHub", "Проект на GitHub");
        language.message("Contact on Bluesky", "Связаться в Bluesky");
        language.message("Connect to the internet to open this link.",
            "Чтобы открыть ссылку, подключитесь к интернету.");
        language.message("No browser is available to open this link.", "Нет браузера для открытия ссылки.");
        language.message("Settings", "Настройки");
        language.message("Library", "Библиотека");
        language.message("Interface language", "Язык интерфейса");
        language.message("Articles and videos stay in their original language.",
            "Статьи и видео остаются на языке оригинала.");
        language.message("Connected to your library.", "Подключение к библиотеке установлено.");
        language.message("Results", "Результаты");
        language.message("Browse", "Обзор");
        language.message("results", "результаты");
        language.message("library", "библиотека");
        language.message("unavailable", "недоступно");
        language.message("Cancelled. Nothing changed.", "Отменено. Ничего не изменилось.");
        language.message("Export bookmarks", "Экспорт закладок");
        language.message("Review import", "Проверка импорта");
        language.message("Import complete", "Импорт завершён");
        language.message("Current library", "Текущая библиотека");
        language.message("Move your bookmarks and collections between devices using a file.",
            "Переносите закладки и коллекции между устройствами с помощью файла.");
        language.message("Import bookmarks", "Импорт закладок");
        language.message("Downloads and reading history stay on this device.",
            "Загрузки и история чтения останутся на этом устройстве.");
        language.message("Includes unresolved bookmarks with their original sources and collections.",
            "Включены и закладки без подтверждённых совпадений с исходными источниками и коллекциями.");
        language.message("Keep this file private", "Храните файл в тайне");
        language.message("Anyone with the file can read titles, medicine names and saved locations. Choose a trusted folder.",
            "Любой, у кого есть файл, сможет прочитать заголовки, названия лекарств и сохранённые места. Выберите надёжную папку.");
        language.message("No passwords, downloads, reading history or device paths are included.",
            "В файл не входят пароли, загрузки, история чтения и пути к файлам на устройстве.");
        language.message("Choose where to save", "Выбрать место сохранения");
        language.message("No bookmarks or collections changed.", "Закладки и коллекции не изменились.");
        language.message("Choose another file", "Выбрать другой файл");
        language.message("Destination", "Место назначения");
        language.message("Same NOMAD address", "Тот же адрес NOMAD");
        language.message("Different NOMAD address", "Другой адрес NOMAD");
        language.message("Bookmarks added", "Добавлено закладок");
        language.message("Collections added", "Добавлено коллекций");
        language.message("Already saved", "Уже сохранено");
        language.message("New collections", "Новые коллекции");
        language.message("Nothing new to merge. Your matches and collections stay as they are.",
            "Нет новых данных для объединения. Совпадения и коллекции останутся без изменений.");
        language.message("Existing bookmarks keep their collections and gain the new ones.",
            "Существующие закладки останутся в прежних коллекциях и будут добавлены в новые.");
        language.message("All bookmarks imported.", "Все закладки импортированы.");
        language.message("View Saved", "Открыть сохранённое");
        language.message("Needs a verified label ID.", "Требуется подтверждённый идентификатор инструкции.");
        language.message("All bookmarks will be imported. You can resolve unavailable or uncertain matches later in Saved.",
            "Все закладки будут импортированы. Недоступные или сомнительные совпадения можно уточнить позже в разделе «Сохранённое».");
        language.message("Add memberships to existing bookmarks.",
            "Добавить существующие закладки в дополнительные коллекции.");
        language.message("Keep collections separate", "Не объединять коллекции");
        language.message("No media will be downloaded.", "Медиафайлы скачиваться не будут.");
        language.message("Import all bookmarks", "Импортировать все закладки");
        language.message("Choose the edition you want.", "Выберите нужное издание.");
        language.message("Link this bookmark to the selected edition? Your collections will stay the same.",
            "Связать закладку с выбранным изданием? Ваши коллекции не изменятся.");
        language.message("Link bookmark", "Связать закладку");
        language.message("Only a verified label set ID can reconnect this bookmark.",
            "Для восстановления связи этой закладки нужен подтверждённый идентификатор набора инструкций.");
        language.message("Choose a matching edition.", "Выберите подходящее издание.");
        language.message("This item is missing from this library.", "Этого элемента нет в библиотеке.");
        language.message("No file picker available.", "Нет приложения для выбора файла.");
        language.message("Saving…", "Сохранение…");
        language.message("File saved. Move it to your other device.",
            "Файл сохранён. Перенесите его на другое устройство.");
        language.message("Reading bookmarks…", "Чтение закладок…");
        language.message("Importing…", "Импорт…");
        language.message("Checking bookmarks…", "Проверка закладок…");
        language.message("Bookmark file", "Файл закладок");
        language.message("Library changed. Review again.", "Библиотека изменилась. Повторите проверку.");
        language.message("Checking availability…", "Проверка доступности…");
        language.message("Bookmark reconnected.", "Связь закладки восстановлена.");
        language.message("No verified match yet. Bookmark kept.",
            "Подтверждённого совпадения пока нет. Закладка сохранена.");
        language.message("Couldn’t verify this item. Status unchanged. Try again.",
            "Не удалось проверить элемент. Статус не изменился. Повторите попытку.");
        language.message("Incomplete or invalid file", "Неполный или некорректный файл");
        language.message("Couldn’t save file", "Не удалось сохранить файл");
        language.message("Unsupported version", "Неподдерживаемая версия");
        language.message("Import failed", "Не удалось выполнить импорт");
        language.message("Export the bookmarks again and choose the new file.",
            "Снова экспортируйте закладки и выберите новый файл.");
        language.message("Discard any incomplete copy and choose a writable folder.",
            "Удалите неполную копию и выберите папку, доступную для записи.");
        language.message("Choose a version 1 bookmark file.", "Выберите файл закладок версии 1.");
        language.message("Check the file, connection and free space. Then choose the file again.",
            "Проверьте файл, подключение и свободное место. Затем снова выберите файл.");
        language.message("Search in %1$s", "Поиск в «%1$s»");
        language.message("Try %1$s", "Поиск: «%1$s»");
        language.message("Play %1$s", "Воспроизвести «%1$s»");
        language.message("Back to %1$s", "Назад к «%1$s»");
        language.message("Video · %1$s", "Видео · %1$s");
        language.message("Saved place · %1$s", "Сохранённое место · %1$s");
        language.message("Generic name · %1$s", "Непатентованное название · %1$s");
        language.message("Sorted by %1$s.", "Сортировка: %1$s.");
        language.message("Titles only in %1$s.", "Только заголовки в «%1$s».");
        language.message("Couldn’t search %1$s.", "Не удалось выполнить поиск в «%1$s».");
        language.message("Search is still unavailable in %1$s.", "Поиск в «%1$s» по-прежнему недоступен.");
        language.message("Search is unavailable in %1$s.", "Поиск в «%1$s» недоступен.");
        language.message("More results couldn’t be loaded from %1$s.",
            "Не удалось загрузить другие результаты из «%1$s».");
        language.message("More %1$s", "Ещё · %1$s");
        language.message("Unavailable: %1$s", "Недоступно: %1$s");
        language.message("Video and all %1$s", "Видео и все субтитры (%1$s)");
        language.message("%1$s removed from Saved.", "Из сохранённого удалено: %1$s.");
        language.message("%1$s · On this map", "%1$s · На этой карте");
        language.message("%1$d hr", "%1$d ч");
        language.message("%1$d min", "%1$d мин");
        language.message("%1$d sec", "%1$d с");
        language.message("%1$d selected", "Выбрано: %1$d");
        language.message("%1$d selected.", "Выбрано: %1$d.");
        language.message("Free up %1$s on this phone.", "Освободите %1$s на телефоне.");
        language.message("Free up %1$s and try again.", "Освободите %1$s и повторите попытку.");
        language.message("%1$.1f MB", "%1$.1f МБ");
        language.message("%1$.1f of %2$s", "%1$.1f из %2$s");
        language.message("%1$s of %2$s", "%1$s из %2$s");
        language.message("Estimated accuracy: %1$d m", "Примерная точность: %1$d м");
        language.message("Estimated accuracy: %1$s km", "Примерная точность: %1$s км");
        language.message("No matches in %1$s. Try another word.", "В «%1$s» совпадений нет. Попробуйте другое слово.");
        language.message("No %1$s found in the sources that responded.",
            "%1$s · В ответивших источниках ничего не найдено.");
        language.message("%1$s couldn’t be searched.", "Не удалось выполнить поиск: %1$s.");
        language.message("Filter (%1$d)", "Фильтр (%1$d)");
        language.message("Status (%1$d)", "Статус (%1$d)");
        language.message("Continue reading, %1$s, %2$s", "Продолжить чтение, %1$s, %2$s");
        language.message("Video options, %1$s", "Параметры видео, %1$s");
        language.message("More options for %1$s", "Другие параметры для «%1$s»");
        language.message("Edit %1$s", "Изменить «%1$s»");
        language.message("Back, %1$s", "Назад, %1$s");
        language.message("%1$s. Sort by %2$s. Tap to sort by %3$s.",
            "%1$s. Сортировка: %2$s. Нажмите, чтобы изменить порядок: %3$s.");
        language.message("Lat  %1$s\nLon  %2$s", "Широта  %1$s\nДолгота  %2$s");
        language.message("%1$s collections returned results.", "Языки коллекций с результатами: %1$s.");
        language.message("Kiwix couldn’t search the %1$d collections listed here because each contains multiple languages.",
            "Kiwix не удалось выполнить поиск в перечисленных коллекциях (%1$d), так как в каждой из них есть материалы на нескольких языках.");
        language.message("%1$s (%2$d)", "%1$s (%2$d)");
        language.message("Unavailable · %1$d   Needs review · %2$d", "Недоступно · %1$d   Требуется проверка · %2$d");
        language.message("Bookmarks · %1$d     Collections · %2$d", "Закладки · %1$d     Коллекции · %2$d");
        language.message("Collections · %1$s", "Коллекции · %1$s");
        language.message("%1$s and %2$s", "%1$s и %2$s");
        language.message("%1$s, and %2$s", "%1$s и %2$s");
        language.message("Your bookmark will stay.", "Ваша закладка сохранится.");
        language.message("Some saved items are unavailable.", "Некоторые сохранённые элементы недоступны.");
        language.message("Leave a group empty to include all.", "Оставьте группу пустой, чтобы включить все варианты.");
        language.message("%1$s, Bookmarked", "%1$s, в закладках");
        language.message("%1$s, expanded", "%1$s, развёрнуто");
        language.message("%1$s, collapsed", "%1$s, свёрнуто");
        language.message("Pause %1$s", "Приостановить «%1$s»");
        language.message("Focus on %1$s", "Показать только «%1$s»");
        language.message("Show both medicines, %1$s", "Показать оба лекарства, %1$s");
        language.message("Still couldn’t search %1$s.", "Повторный поиск в «%1$s» не удался.");
        language.message("%1$s including %2$s", "%1$s, включая %2$s");
        language.message("Copy %1$s coordinates, latitude %2$s, longitude %3$s",
            "Скопировать координаты: %1$s, широта %2$s, долгота %3$s");
        language.message("Copy %1$s coordinates, %2$s, latitude %3$s, longitude %4$s",
            "Скопировать координаты: %1$s, %2$s, широта %3$s, долгота %4$s");
        language.message("%1$s map. Use the arrow keys to pan.",
            "Карта «%1$s». Перемещайтесь с помощью клавиш со стрелками.");
        language.message("Press Enter to use the map center.", "Чтобы использовать центр карты, нажмите Enter.");
        language.message("%1$s is still unavailable.", "По-прежнему недоступно: %1$s.");
        language.message("maps %1$s", "карты %1$s");
        language.message("Relevance", "По релевантности");
        language.message("A–Z", "А–Я");
        language.message("Z–A", "Я–А");
        language.message("%1$s, %2$s", "%1$s, %2$s");
        language.message("%1$s, %2$s, %3$s", "%1$s, %2$s, %3$s");
        language.message("%1$s, %2$s, Change", "%1$s, %2$s, Изменить");
        language.message("%1$s · %2$s", "%1$s · %2$s");
        language.message("%1$s %2$s", "%1$s %2$s");
        language.message("%1$s %2$s, %3$s", "%1$s %2$s, %3$s");
        language.message("More options for %1$s, %2$s", "Другие параметры для «%1$s», %2$s");
        language.message("Back to Library", "Назад в библиотеку");
        language.message("Back to Search results", "Назад к результатам поиска");
        language.message("Back to Results", "Назад к результатам");
        language.message("Original", "Original");
        language.message("Daylight", "Дневная");
        language.message("Night", "Ночная");

        language.quantity(Count.TRACKS, "%1$d дорожка субтитров", "%1$d дорожки субтитров", "%1$d дорожек субтитров");
        language.quantity(Count.MATCHES, "%1$d совпадение", "%1$d совпадения", "%1$d совпадений");
        language.quantity(Count.ITEMS, "%1$d элемент.", "%1$d элемента.", "%1$d элементов.");
        language.quantity(Count.REMOVED, "Удалена %1$d закладка.", "Удалено %1$d закладки.", "Удалено %1$d закладок.");
        language.quantity(Count.COLLECTIONS, "%1$d коллекция", "%1$d коллекции", "%1$d коллекций");
        language.quantity(Count.SKIPPED,
            "Пропущена %1$d многоязычная коллекция",
            "Пропущены %1$d многоязычные коллекции",
            "Пропущено %1$d многоязычных коллекций");
        language.quantity(Count.UNAVAILABLE,
            "%1$d коллекция недоступна",
            "%1$d коллекции недоступны",
            "%1$d коллекций недоступны");
        language.quantity(Count.NOT_SEARCHED,
            "Поиск не выполнен в %1$d коллекции",
            "Поиск не выполнен в %1$d коллекциях",
            "Поиск не выполнен в %1$d коллекциях");
        language.quantity(Count.STILL_UNAVAILABLE,
            "%1$d коллекция по-прежнему недоступна.",
            "%1$d коллекции по-прежнему недоступны.",
            "%1$d коллекций по-прежнему недоступны.");
        language.quantity(Count.MORE_RESULTS,
            "Показан ещё %1$d результат.",
            "Показано ещё %1$d результата.",
            "Показано ещё %1$d результатов.");
    }
}
