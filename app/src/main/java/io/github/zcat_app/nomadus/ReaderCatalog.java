package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderLanguage.ENGLISH;
import static io.github.zcat_app.nomadus.ReaderLanguage.CZECH;
import static io.github.zcat_app.nomadus.ReaderText.Count;

/** English messages double as lookup keys. Numbered arguments may move in translation. */
final class ReaderCatalog {
    private ReaderCatalog() {}

    private static void message(String english, String czech) {
        ENGLISH.message(english, english);
        CZECH.message(english, czech);
    }

    static void load() {
        message("Review matches", "Porovnat shody");
        message("OK", "OK");
        message("Done", "Hotovo");
        message("Check availability", "Zkontrolovat dostupnost");
        message("Bookmarks", "Záložky");
        message("Needs review", "Vyžaduje kontrolu");
        message("Unavailable", "Nedostupné");
        message("Available", "Dostupné");
        message("Status", "Stav");
        message("Clear status", "Zrušit výběr stavů");
        message("No selection shows all statuses.", "Bez výběru se zobrazí všechny stavy.");
        message("Continue reading", "Pokračovat ve čtení");
        message("Clear reading position", "Vymazat pozici čtení");
        message("Clear reading position?", "Vymazat pozici čtení?");
        message("Clear", "Vymazat");
        message("Remove %1$s from Continue reading in this library. Bookmarks and downloads will stay on this phone.",
            "Odebrat článek %1$s z nabídky Pokračovat ve čtení v této knihovně. Záložky a stažené soubory v telefonu zůstanou.");
        message("Couldn’t clear reading position.", "Pozici čtení se nepodařilo vymazat.");
        message("Article updated", "Článek byl aktualizován");
        message("We couldn’t find your passage in the updated article. Start at the beginning?",
            "V aktualizovaném článku se nepodařilo najít místo, kde jste skončili. Začít od začátku?");
        message("Start at beginning", "Začít od začátku");
        message("You’re offline", "Jste offline");
        message("Edition unavailable", "Vydání není dostupné");
        message("This article isn’t on this phone. Reconnect to your library to continue. Your position is saved.",
            "Tento článek není v telefonu. Chcete-li pokračovat, připojte se znovu ke knihovně. Pozice je uložená.");
        message("This edition of %1$s is unavailable in your library. Your position is saved.",
            "Toto vydání zdroje %1$s není v knihovně dostupné. Pozice je uložená.");
        message("Uninstalling Nomadus deletes articles and videos downloaded in this app.",
            "Odinstalováním aplikace Nomadus se smažou články a videa stažené v této aplikaci.");
        message("Download article?", "Stáhnout článek?");
        message("Download video?", "Stáhnout video?");
        message("Download", "Stáhnout");
        message("Download for offline watching", "Stáhnout ke sledování offline");
        message("Remove download?", "Odstranit staženou kopii?");
        message("Remove", "Odstranit");
        message("Downloading video", "Stahování videa");
        message("Download interrupted", "Stahování přerušeno");
        message("Not enough space", "Nedostatek místa");
        message("Saving captions…", "Ukládání titulků…");
        message("Size unavailable", "Velikost není dostupná");
        message("Checking size…", "Zjišťování velikosti…");
        message("Video without captions", "Video bez titulků");
        message("Watch offline in Videos → Downloads.", "Sledujte offline v sekci Videa → Stažené.");
        message("Check your connection and try again.", "Zkontrolujte připojení a zkuste to znovu.");
        message("Captions", "Titulky");
        message("Some caption tracks are unavailable. This video can’t be downloaded.",
            "Některé titulky nejsou dostupné. Toto video nelze stáhnout.");
        message("No downloads yet. Open an article’s or video’s menu to download it.",
            "Zatím nic není staženo. Článek nebo video stáhnete v jeho nabídce.");
        message("Captions unavailable.", "Titulky nejsou dostupné.");
        message("Off", "Vypnuto");
        message("Save video", "Uložit video");
        message("Video options", "Možnosti videa");
        message("Cancel download", "Zrušit stahování");
        message("Back to Downloads", "Zpět ke staženým");
        message("No downloads yet. Open a video’s menu to download it.",
            "Zatím nic není staženo. Video stáhnete v jeho nabídce.");
        message("Connect to NOMAD to search for videos.", "Pro vyhledávání videí se připojte k serveru NOMAD.");
        message("Creator", "Autor");
        message("Finish the current download first.", "Nejprve dokončete probíhající stahování.");
        message("All saved", "Vše uložené");
        message("Downloads", "Stažené");
        message("On this phone", "V tomto telefonu");
        message("Server version", "Verze na serveru");
        message("Download for offline reading", "Stáhnout ke čtení offline");
        message("Read server version", "Číst verzi ze serveru");
        message("Read downloaded copy", "Číst staženou kopii");
        message("Update download", "Aktualizovat staženou kopii");
        message("Remove download", "Odstranit staženou kopii");
        message("Downloading article", "Stahování článku");
        message("Updating download", "Aktualizace stažené kopie");
        message("Update available", "K dispozici je aktualizace");
        message("New edition on server", "Na serveru je nové vydání");
        message("Update", "Aktualizovat");
        message("View", "Zobrazit");
        message("Dismiss", "Skrýt");
        message("Retry", "Zkusit znovu");
        message("Update failed", "Aktualizace se nezdařila");
        message("Download failed", "Stažení se nezdařilo");
        message("Your copy is still available.", "Vaše kopie je stále k dispozici.");
        message("Couldn’t remove download.", "Staženou kopii se nepodařilo odstranit.");
        message("No downloads yet. Open an article’s menu to download it.",
            "Zatím nic není staženo. Článek stáhnete v jeho nabídce.");
        message("Multiple languages", "Více jazyků");
        message("Without pictures", "Bez obrázků");
        message("Wikipedia", "Wikipedie");
        message("Czech", "Čeština");
        message("Search health and medicine", "Hledat ve zdraví a medicíně");
        message("Search all videos", "Hledat ve všech videích");
        message("Search books and guides", "Hledat v knihách a příručkách");
        message("Search all collections", "Hledat ve všech sbírkách");
        message("Search entire library", "Hledat v celé knihovně");
        message("Find a source", "Najít zdroj");
        message("No matching sources.", "Žádné odpovídající zdroje.");
        message("Clear selection", "Zrušit výběr");
        message("No selection shows all subjects.", "Bez výběru se zobrazí všechna témata.");
        message("Couldn’t search this section.", "Tuto sekci se nepodařilo prohledat.");
        message("Search all editions", "Hledat ve všech vydáních");
        message("Selection of 100 articles", "Výběr 100 článků");
        message("Medical encyclopedia", "Lékařská encyklopedie");
        message("No selection shows all sources.", "Bez výběru se zobrazí všechny zdroje.");
        message("Showing all sources.", "Zobrazují se všechny zdroje.");
        message("Couldn’t load the Wikipedia editions.", "Vydání Wikipedie se nepodařilo načíst.");
        message("This edition is no longer available.", "Toto vydání už není dostupné.");
        message("Couldn’t search this edition.", "Toto vydání se nepodařilo prohledat.");
        message("No Wikipedia editions are installed.", "Není nainstalováno žádné vydání Wikipedie.");
        message("Try loading editions again", "Zkusit znovu načíst vydání");
        message("Try aspirin", "Zkuste aspirin");
        message("Try bottled water", "Zkuste bottled water");
        message("Try voda", "Zkuste voda");
        message("Full edition", "Úplné vydání");
        message("English", "Angličtina");
        message("Books & guides", "Knihy a příručky");
        message("Cooking, repairs and learning", "Vaření, opravy a vzdělávání");
        message("Cooking", "Vaření");
        message("Recipes and kitchen skills", "Recepty a kuchařské dovednosti");
        message("Home repair", "Opravy v domácnosti");
        message("Fix things around the house", "Jak opravit věci doma");
        message("Water & outdoors", "Voda a příroda");
        message("Water, trails and camping", "Voda, turistika a táboření");
        message("Learning", "Vzdělávání");
        message("Books, courses and lessons", "Knihy, kurzy a lekce");
        message("Technology", "Technologie");
        message("Computing and electronics", "Výpočetní technika a elektronika");
        message("More reference books", "Další referenční knihy");
        message("Other books and guides", "Další knihy a příručky");
        message("Video collections", "Sbírky videí");
        message("Talks and how-to videos", "Přednášky a návody");
        message("All collections", "Všechny sbírky");
        message("Browse every collection in the library", "Procházet všechny sbírky v knihovně");
        message("Try hinge", "Zkuste „pant“");
        message("Try water", "Zkuste „voda“");
        message("Search", "Hledat");
        message("Step-by-step repair guides for everyday devices", "Podrobné návody na opravy běžných zařízení");
        message("Questions and answers about home improvement", "Otázky a odpovědi o vylepšování domácnosti");
        message("Advice for woodworkers", "Rady pro práci se dřevem");
        message("Vehicle repair and maintenance questions", "Otázky k opravám a údržbě vozidel");
        message("Water collection and purification", "Získávání a čištění vody");
        message("Open courses and learning resources", "Otevřené kurzy a výukové materiály");
        message("The offline encyclopedia", "Offline encyklopedie");
        message("A selection of 100 Wikipedia articles", "Výběr 100 článků z Wikipedie");
        message("Short animated lessons", "Krátké animované lekce");
        message("Talks from TED conferences", "Přednášky z konferencí TED");
        message("Practical videos about emergency preparedness", "Praktická videa o přípravě na mimořádné události");
        message("Location is unavailable. Check that location is on and try again.",
            "Poloha není dostupná. Zkontrolujte, zda je určování polohy zapnuté, a zkuste to znovu.");
        message("The phone could not find your location in time. Try again with a clearer view of the sky.",
            "Telefon nedokázal včas určit vaši polohu. Zkuste to znovu na místě s lepším výhledem na oblohu.");
        message("Use your phone’s location to center this map once.",
            "Jednorázově vycentrujte mapu podle polohy telefonu.");
        message("Location lookup stopped.", "Určování polohy bylo zastaveno.");
        message("Location access is off. You can allow it in Android Settings under Apps → Nomadus → Permissions.",
            "Přístup k poloze je vypnutý. Povolte ho v nastavení Androidu v části Aplikace → Nomadus → Oprávnění.");
        message("Explore maps", "Procházet mapy");
        message("Back to Settings", "Zpět do nastavení");
        message("Back to Connection", "Zpět k připojení");
        message("Back to Saved places", "Zpět na uložená místa");
        message("Back to Maps", "Zpět na mapy");
        message("Saved places", "Uložená místa");
        message("Offline map", "Offline mapa");
        message("Maps", "Mapy");
        message("Back to Home", "Zpět na hlavní stránku");
        message("See the whole world", "Zobrazit celý svět");
        message("Regional map", "Regionální mapa");
        message("No maps are available from this library.", "V této knihovně nejsou dostupné žádné mapy.");
        message("World overview and regional maps", "Mapa světa a regionální mapy");
        message("Your personal address book", "Váš osobní adresář");
        message("Saved places could not be read on this device.", "Na tomto zařízení se nepodařilo načíst uložená místa.");
        message("No saved places. Save a spot from a map to find it here.",
            "Zatím žádná uložená místa. Uložte místo na mapě a najdete ho zde.");
        message("Opening map…", "Otevírání mapy…");
        message("Zoom in", "Přiblížit");
        message("Zoom out", "Oddálit");
        message("Map", "Mapa");
        message("Saved", "Uložené");
        message("Place saved", "Místo uloženo");
        message("Map options", "Možnosti mapy");
        message("Collapse map search", "Sbalit vyhledávání na mapě");
        message("Place or lat, lon", "Místo nebo souřadnice");
        message("Place or coordinates", "Místo nebo souřadnice");
        message("Search this map", "Hledat na této mapě");
        message("Expand map search", "Rozbalit vyhledávání na mapě");
        message("Map moved. Search again to find places in this view.",
            "Mapa se posunula. Vyhledejte místa v této oblasti znovu.");
        message("Cancel", "Zrušit");
        message("Close", "Zavřít");
        message("Drop a pin", "Umístit špendlík");
        message("Tap a spot, or move the map and use its center.",
            "Klepněte na místo nebo posuňte mapu a použijte její střed.");
        message("Use map center", "Použít střed mapy");
        message("My location", "Moje poloha");
        message("Map options ⌄", "Možnosti mapy ⌄");
        message("Map options ⌃", "Možnosti mapy ⌃");
        message("Expanded", "Rozbaleno");
        message("Collapsed", "Sbaleno");
        message("Save", "Uložit");
        message("Center pin", "Vycentrovat špendlík");
        message("pin", "špendlík");
        message("map center", "střed mapy");
        message("Map coordinates", "Souřadnice na mapě");
        message("Coordinates copied", "Souřadnice zkopírovány");
        message("Finding your location…", "Určování polohy…");
        message("Show my location", "Zobrazit moji polohu");
        message("Try again", "Zkusit znovu");
        message("Your location is outside the area shown by this map.", "Vaše poloha je mimo oblast této mapy.");
        message("Save place", "Uložit místo");
        message("Place name", "Název místa");
        message("Enter a place name.", "Zadejte název místa.");
        message("Could not save this place on this device. Try again.",
            "Místo se do zařízení nepodařilo uložit. Zkuste to znovu.");
        message("Map unavailable", "Mapa není dostupná");
        message("Some map data could not be loaded.", "Některá mapová data se nepodařilo načíst.");
        message("Choose a spot within this map.", "Vyberte místo na této mapě.");
        message("The map viewer could not display this map. Try opening it again.",
            "Prohlížeč map nedokázal tuto mapu zobrazit. Zkuste ji znovu otevřít.");
        message("The map is still unavailable. Check your NOMAD connection and try again.",
            "Mapa stále není dostupná. Zkontrolujte připojení k NOMADu a zkuste to znovu.");
        message("Check your connection to the NOMAD server, then try again.",
            "Zkontrolujte připojení k serveru NOMAD a zkuste to znovu.");
        message("A browser is needed to open the map credits.",
            "K otevření informací o autorech mapy je potřeba prohlížeč.");
        message("On this map", "Na této mapě");
        message("Search places in view, saved places, or latitude, longitude.",
            "Hledejte místa v zobrazené oblasti, uložená místa nebo zadejte zeměpisnou šířku a délku.");
        message("Check the values and enter latitude, longitude.",
            "Zkontrolujte údaje a zadejte zeměpisnou šířku a délku.");
        message("Go to coordinates", "Přejít na souřadnice");
        message("Selected coordinates", "Vybrané souřadnice");
        message("Those coordinates are outside this map’s coverage.", "Tyto souřadnice leží mimo oblast této mapy.");
        message("Showing the first 50 matches. Type to narrow the results.",
            "Zobrazeno prvních 50 výsledků. Upřesněte hledání.");
        message("Finding places in this view…", "Hledání míst v zobrazené oblasti…");
        message("No matching places in this view. Pan and search again, or try a saved name or coordinates.",
            "V této oblasti není žádná shoda. Posuňte mapu a hledejte znovu nebo zkuste uložený název či souřadnice.");
        message("Back", "Zpět");
        message("Bookmark article", "Přidat článek do záložek");
        message("Article options", "Možnosti článku");
        message("This page is unavailable.", "Tato stránka není dostupná.");
        message("Remove bookmark", "Odebrat záložku");
        message("Bookmarked", "V záložkách");
        message("Save article", "Uložit článek");
        message("Couldn’t update Saved articles.", "Uložené články se nepodařilo aktualizovat.");
        message("Bookmark removed", "Záložka odebrána");
        message("Added to Saved articles", "Přidáno do uložených článků");
        message("Back to matching labels", "Zpět na odpovídající informace o léčivech");
        message("Back to search results", "Zpět na výsledky hledání");
        message("Opening label…", "Otevírání informací o léčivu…");
        message("Label no longer available", "Informace o léčivu už nejsou dostupné");
        message("Label couldn’t be read", "Informace o léčivu se nepodařilo načíst");
        message("This library no longer has the selected label.",
            "Tato knihovna už neobsahuje vybrané informace o léčivu.");
        message("The library returned a response Nomadus couldn’t read.",
            "Knihovna vrátila odpověď, kterou Nomadus nedokáže přečíst.");
        message("Product NDC", "Kód NDC přípravku");
        message("Label date", "Datum informací o léčivu");
        message("Route", "Způsob podání");
        message("Product type", "Typ přípravku");
        message("Read boxed warning", "Přečíst zvýrazněné varování");
        message("Read warnings", "Přečíst upozornění");
        message("The source label has no text sections.", "Zdroj neobsahuje žádné textové oddíly.");
        message("Source", "Zdroj");
        message("U.S. Food & Drug Administration drug labeling via openFDA",
            "Informace o léčivech amerického Úřadu pro kontrolu potravin a léčiv přes openFDA");
        message("Label set ID", "ID sady informací o léčivu");
        message("SPL ID", "ID SPL");
        message("Version", "Verze");
        message("Last refreshed by NOMAD", "Poslední aktualizace v NOMADu");
        message("Medicine", "Léčivo");
        message("Your articles, videos, places and medicine labels", "Články, videa, místa a informace o léčivech");
        message("Save medicine label", "Uložit informace o léčivu");
        message("Couldn’t read Saved medicine labels.", "Uložené informace o léčivech se nepodařilo načíst.");
        message("Couldn’t reach this library. Reconnect and try again.",
            "Knihovna není dostupná. Připojte se a zkuste to znovu.");
        message("This library now returns a different label. Your saved label couldn’t be opened.",
            "Knihovna teď vrací jiné informace o léčivu. Uložené informace nelze otevřít.");
        message("Nothing saved here yet. Bookmark an article, video or medicine label, or save a place on the map.",
            "Zatím tu nic není. Uložte si článek, video, informace o léčivu nebo místo na mapě.");
        message("Medicine label", "Informace o léčivu");
        message("Back to library", "Zpět do knihovny");
        message("Back to Health & medicine", "Zpět na zdraví a medicínu");
        message("Compare medicines", "Porovnat léčiva");
        message("View two medicine labels by topic", "Porovnejte informace o dvou léčivech podle tématu");
        message("Compare published label information. This does not check whether the medicines are safe to take together.",
            "Porovnejte zveřejněné informace o léčivech. Toto srovnání neověřuje, zda je bezpečné užívat léčiva společně.");
        message("Choose a medicine", "Vybrat léčivo");
        message("Choose another medicine", "Vybrat druhé léčivo");
        message("Back to comparison", "Zpět na porovnání");
        message("No medicines match that name.", "Tomuto názvu neodpovídají žádná léčiva.");
        message("Already selected", "Již vybráno");
        message("Change", "Změnit");
        message("Compare by topic", "Porovnat podle tématu");
        message("Medicine details", "Podrobnosti o léčivu");
        message("Uses", "Použití");
        message("Dosage and administration", "Dávkování a podání");
        message("Drug interactions", "Lékové interakce");
        message("Generic name", "Generický název");
        message("Manufacturer", "Výrobce");
        message("When using", "Při užívání");
        message("Stop use", "Ukončení užívání");
        message("Could not load the label text.", "Text informací o léčivu se nepodařilo načíst.");
        message("This section is missing from the source label.", "Tato část ve zdrojových informacích o léčivu chybí.");
        message("Not listed", "Neuvedeno");
        message("Show both", "Zobrazit obě");
        message("Back to Medicines", "Zpět na léčiva");
        message("Back to situations", "Zpět na situace");
        message("Medicines", "Léčiva");
        message("Find and read medicine labels", "Vyhledat a přečíst informace o léčivech");
        message("Search by name", "Hledat podle názvu");
        message("Look up a brand or generic name", "Vyhledat obchodní nebo generický název");
        message("Browse by situation", "Procházet podle situace");
        message("Choose a topic to find matching labels", "Vyberte téma a najděte odpovídající informace o léčivech");
        message("Matches from label text.", "Shody v textu informací o léčivech.");
        message("Health & medicine", "Zdraví a medicína");
        message("Brand or generic name", "Obchodní nebo generický název");
        message("More medicine labels", "Další informace o léčivech");
        message("Enter a brand or generic name.", "Zadejte obchodní nebo generický název.");
        message("Enter 200 characters or fewer.", "Zadejte nejvýše 200 znaků.");
        message("No medicine labels match that name.", "Tomuto názvu neodpovídají žádné informace o léčivech.");
        message("Loading…", "Načítání…");
        message("Retrying…", "Nový pokus…");
        message("Loading situations…", "Načítání situací…");
        message("Situations unavailable", "Situace nejsou dostupné");
        message("Try to load the situations from this library again.", "Zkuste znovu načíst situace z této knihovny.");
        message("This library has no situations to browse.", "V této knihovně nejsou žádné situace k procházení.");
        message("Loading matching labels…", "Načítání odpovídajících informací o léčivech…");
        message("Situation no longer available", "Situace už není dostupná");
        message("Go back to choose another situation.", "Vraťte se a vyberte jinou situaci.");
        message("No matching labels. Choose another situation to continue browsing.",
            "Žádná shoda. Vyberte jinou situaci.");
        message("Matching labels unavailable", "Odpovídající informace o léčivech nejsou dostupné");
        message("Try to load the matching labels from this library again.", "Zkuste je znovu načíst z této knihovny.");
        message("Enter your NOMAD server address.", "Zadejte adresu serveru NOMAD.");
        message("Check the address. Try a server name or an address like 10.0.0.8:8080.",
            "Zkontrolujte adresu. Zkuste název serveru nebo adresu jako 10.0.0.8:8080.");
        message("Allow local network access to open this library.", "Pro otevření knihovny povolte přístup k místní síti.");
        message("Local network access is off. Allow Nearby devices for Nomadus, then reconnect.",
            "Přístup k místní síti je vypnutý. Povolte aplikaci Nomadus přístup k okolním zařízením a znovu se připojte.");
        message("Connecting…", "Připojování…");
        message("Your library is open.", "Knihovna je otevřená.");
        message("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.",
            "K NOMADu se nelze připojit. Zkontrolujte adresu a připojení k jeho Wi-Fi a zkuste to znovu.");
        message("Connect", "Připojit");
        message("More options", "Další možnosti");
        message("Connection", "Připojení");
        message("Theme", "Motiv");
        message("‹  Back to library", "‹  Zpět do knihovny");
        message("Open your library", "Otevřete knihovnu");
        message("Join the same Wi-Fi as NOMAD.", "Připojte se ke stejné síti Wi-Fi jako NOMAD.");
        message("Server address", "Adresa serveru");
        message("Open Android Settings", "Otevřít nastavení Androidu");
        message("Where do I find the address?", "Kde najdu adresu?");
        message("Ask the person who set up NOMAD for its local web address. You can paste the full address here.",
            "Požádejte správce NOMADu o místní webovou adresu. Můžete sem vložit celou adresu.");
        message("Search your library", "Hledat v knihovně");
        message("Explore the library", "Procházet knihovnu");
        message("Your articles, videos and places", "Vaše články, videa a místa");
        message("Offline encyclopedia", "Offline encyklopedie");
        message("World and regional maps", "Světové a regionální mapy");
        message("Videos", "Videa");
        message("Health guides and medicine information", "Zdravotní příručky a informace o lécích");
        message("No collections are available yet.", "Zatím nejsou dostupné žádné sbírky.");
        message("All", "Vše");
        message("Articles", "Články");
        message("Places", "Místa");
        message("Saved articles", "Uložené články");
        message("Filter", "Filtr");
        message("Add bookmark", "Přidat záložku");
        message("Search Saved", "Hledat v uložených");
        message("Couldn’t read Saved articles.", "Nepodařilo se načíst uložené články.");
        message("Couldn’t read Saved videos.", "Nepodařilo se načíst uložená videa.");
        message("Couldn’t read Saved places.", "Nepodařilo se načíst uložená místa.");
        message("Search saved items", "Hledat v uložených položkách");
        message("Search cleared.", "Hledání zrušeno.");
        message("Search applied.", "Vyhledáno.");
        message("Type", "Typ");
        message("Library category", "Kategorie knihovny");
        message("Uncategorized", "Bez kategorie");
        message("No selection shows all types.", "Bez výběru se zobrazí všechny typy.");
        message("Showing every type.", "Zobrazeny všechny typy.");
        message("No matching saved items.", "Žádná uložená položka neodpovídá hledání.");
        message("Nothing saved here yet. Bookmark an article or video, or save a place on the map.",
            "Zatím tu nic není. Uložte si článek, video nebo místo na mapě.");
        message("Clear filters", "Zrušit filtry");
        message("Filters cleared.", "Filtry zrušeny.");
        message("Remove from Saved", "Odebrat z uložených");
        message("This collection is unavailable.", "Tato sbírka není dostupná.");
        message("Couldn’t update Saved. Try again.", "Uložené položky se nepodařilo aktualizovat. Zkuste to znovu.");
        message("No saved articles. Use the bookmark in an article’s toolbar to save it.",
            "Žádné uložené články. Článek uložíte pomocí záložky na jeho panelu nástrojů.");
        message("Nothing saved here yet.", "Zatím tu nic není.");
        message("Item removed", "Položka odebrána");
        message("Undo", "Zpět");
        message("Saved videos", "Uložená videa");
        message("Close selection", "Ukončit výběr");
        message("Remove selected videos", "Odebrat vybraná videa");
        message("Select items", "Vybrat položky");
        message("Back to results", "Zpět na výsledky");
        message("Back to Videos", "Zpět na videa");
        message("Use the bookmark in a video’s toolbar to save it here.",
            "Video uložíte pomocí záložky na jeho panelu nástrojů.");
        message("Saved videos could not be read on this device.", "Na tomto zařízení se nepodařilo načíst uložená videa.");
        message("Couldn’t remove the selected bookmarks. Try again.",
            "Vybrané záložky se nepodařilo odebrat. Zkuste to znovu.");
        message("Couldn’t restore the bookmarks. Try again.", "Záložky se nepodařilo obnovit. Zkuste to znovu.");
        message("This video’s collection is unavailable.", "Sbírka tohoto videa není dostupná.");
        message("Search this collection", "Hledat v této sbírce");
        message("Open collection", "Otevřít sbírku");
        message("No browser is available.", "Není dostupný žádný prohlížeč.");
        message("Find a collection", "Najít sbírku");
        message("Filter by collection name", "Filtrovat podle názvu sbírky");
        message("Try Urban Prepper", "Zkuste Urban Prepper");
        message("Try iFixit", "Zkuste iFixit");
        message("Clear filter", "Zrušit filtr");
        message("No collections match. Try another name.", "Žádná sbírka neodpovídá. Zkuste jiný název.");
        message("No collections are available.", "Nejsou dostupné žádné sbírky.");
        message("Narrow to a collection", "Zúžit na sbírku");
        message("Enter a search term.", "Zadejte hledaný výraz.");
        message("Enter a word or choose a topic below.", "Zadejte slovo nebo vyberte téma níže.");
        message("Couldn’t search videos.", "Videa se nepodařilo vyhledat.");
        message("Still couldn’t search videos.", "Videa se stále nedaří vyhledat.");
        message("No matches in the sources that responded.", "Ve zdrojích, které odpověděly, nejsou žádné výsledky.");
        message("No matches. Try another search.", "Žádné výsledky. Zkuste jiné hledání.");
        message("Search results", "Výsledky hledání");
        message("No searchable sources are available.", "Nejsou dostupné žádné zdroje pro hledání.");
        message("Try medicine labels again", "Zkusit znovu načíst informace o léčivech");
        message("Unavailable collections", "Nedostupné sbírky");
        message("More results", "Další výsledky");
        message("Retry unavailable collection", "Zkusit znovu nedostupnou sbírku");
        message("Retry unavailable collections", "Zkusit znovu nedostupné sbírky");
        message("This screen is planned for a later native development build.",
            "Tato obrazovka je plánována pro některou z dalších verzí aplikace.");
        message("Unmute", "Zapnout zvuk");
        message("Mute", "Vypnout zvuk");
        message("Fullscreen", "Celá obrazovka");
        message("Playback position", "Pozice přehrávání");
        message("Opening video…", "Otevírání videa…");
        message("Video unavailable. Check your connection to NOMAD.",
            "Video není dostupné. Zkontrolujte připojení k NOMADu.");
        message("Back to Saved", "Zpět na uložené");
        message("Back to Saved videos", "Zpět na uložená videa");
        message("Bookmark video", "Přidat video do záložek");
        message("Couldn’t read Saved videos. Try again.", "Uložená videa se nepodařilo načíst. Zkuste to znovu.");
        message("Added to Saved videos", "Přidáno do uložených videí");
        message("Couldn’t update Saved videos. Try again.", "Uložená videa se nepodařilo aktualizovat. Zkuste to znovu.");
        message("Exit fullscreen", "Ukončit celou obrazovku");
        message("Medicine label search is unavailable.", "Vyhledávání informací o léčivech není dostupné.");
        message("Health guides are unavailable.", "Zdravotní příručky nejsou dostupné.");
        message("The collection catalog is unavailable.", "Katalog sbírek není dostupný.");
        message("Maps are unavailable.", "Mapy nejsou dostupné.");
        message("Some maps are unavailable.", "Některé mapy nejsou dostupné.");
        message("Boxed Warning", "Zvýrazněné varování");
        message("Indications & Usage", "Indikace a použití");
        message("Dosage & Administration", "Dávkování a podávání");
        message("Warnings", "Upozornění");
        message("Drug Interactions", "Lékové interakce");
        message("Contraindications", "Kontraindikace");
        message("When Using", "Při užívání");
        message("Stop Use", "Přestaňte užívat");
        message("Medicine labels", "Informace o léčivech");
        message("World overview", "Přehled světa");
        message("Article", "Článek");
        message("Video", "Video");
        message("Saved place", "Uložené místo");
        message("name, A to Z", "názvu od A do Z");
        message("name, Z to A", "názvu od Z do A");
        message("Newest", "Nejnovější");
        message("save date, newest first", "data uložení od nejnovějších");
        message("Oldest", "Nejstarší");
        message("save date, oldest first", "data uložení od nejstarších");
        message("My collections", "Moje sbírky");
        message("Choose one to narrow Saved in this library.",
            "Vyberte sbírku, kterou chcete zobrazit v uložených položkách této knihovny.");
        message("Unfiled", "Nezařazené");
        message("Edit", "Upravit");
        message("Bookmarks appear here automatically until you add them to a collection.",
            "Záložky se tu zobrazují automaticky, dokud je nepřidáte do sbírky.");
        message("+ New collection", "+ Nová sbírka");
        message("New collection", "Nová sbírka");
        message("Edit collection", "Upravit sbírku");
        message("Collection name", "Název sbírky");
        message("Delete collection", "Smazat sbírku");
        message("Delete “%1$s”?", "Smazat sbírku „%1$s“?");
        message("Your bookmarks and downloads will stay in Saved. Other collections will stay unchanged.",
            "Záložky a stažené soubory zůstanou v uložených položkách. Ostatní sbírky se nezmění.");
        message("Delete", "Smazat");
        message("Create", "Vytvořit");
        message("Enter a collection name.", "Zadejte název sbírky.");
        message("Unfiled is automatic. Choose another name.", "Nezařazené je automatická sbírka. Zvolte jiný název.");
        message("That name is already in use.", "Tento název už se používá.");
        message("Organize bookmark", "Zařadit záložku");
        message("Remove from this collection", "Odebrat z této sbírky");
        message("Removed from collection. Bookmark kept.", "Odebráno ze sbírky. Záložka zůstala.");
        message("Couldn’t read collections.", "Sbírky se nepodařilo načíst.");
        message("No downloads in this view.", "V tomto zobrazení nejsou žádné stažené soubory.");
        message("No unfiled bookmarks.", "Žádné nezařazené záložky.");
        message("No bookmarks in this collection.", "Ve sbírce nejsou žádné záložky.");
        message("Remove from Saved?", "Odebrat z uložených?");
        message("This removes the bookmark from Saved and all your collections.",
            "Záložka se odebere z uložených položek a ze všech vašich sbírek.");
        message("This removes the bookmarks from Saved and all your collections.",
            "Záložky se odeberou z uložených položek a ze všech vašich sbírek.");
        message("The download will stay on this phone.", "Stažená kopie zůstane v tomto telefonu.");
        message("Downloads will stay on this phone.", "Stažené soubory zůstanou v tomto telefonu.");
        message("Bookmark removed. Download kept.", "Záložka odebrána. Stažená kopie zůstala.");
        message("Collections", "Sbírky");
        message("Collection", "Sbírka");
        message("couldn't be searched", "nelze prohledat");
        message("These pages contained no new results. Choose More to keep looking.",
            "Na těchto stránkách nejsou nové výsledky. Pokračujte tlačítkem Další.");
        message("You’ve reached the end of these results.", "Jste na konci výsledků.");
        message("Both collections are still unavailable.", "Obě sbírky jsou stále nedostupné.");
        message("The source is still unavailable.", "Zdroj je stále nedostupný.");
        message("Kiwix couldn’t search the collection listed here because it contains multiple languages.",
            "Kiwix nemohl prohledat uvedenou sbírku, protože obsahuje více jazyků.");
        message("More medicine labels couldn’t be loaded.", "Další informace o léčivech se nepodařilo načíst.");
        message("Searching…", "Vyhledávání…");
        message("Library article", "Článek z knihovny");
        message("full edition", "úplné vydání");
        message("without pictures", "bez obrázků");
        message("World map coverage", "Pokrytí mapy světa");
        message("Offline regional map", "Offline regionální mapa");
        message("Published", "Zveřejněno");
        message("Chapters", "Kapitoly");
        message("Subtitle languages", "Jazyky titulků");
        message("Video details", "Podrobnosti o videu");
        message("Description", "Popis");
        message("Read less", "Méně");
        message("Read more", "Více");
        message("Help", "Nápověda");
        message("Could not load Help. Check your connection to NOMAD.",
            "Nápovědu se nepodařilo načíst. Zkontrolujte připojení k serveru NOMAD.");
        message("About Nomadus", "O aplikaci Nomadus");
        message("Version %1$s · Build\u00a0%2$d", "Verze %1$s · Sestavení\u00a0%2$d");
        message("What’s new", "Co je nového");
        message("Changelog", "Přehled změn");
        message("Release date unavailable", "Datum vydání není k dispozici");
        message("No release notes are available for this build.", "Pro toto sestavení nejsou dostupné poznámky k vydání.");
        message("Version unavailable", "Verze není k dispozici");
        message("Continue reading your last article from the Library.",
            "V knihovně můžete pokračovat ve čtení posledního článku.");
        message("Filter saved items by library category.", "Uložené položky můžete filtrovat podle kategorií knihovny.");
        message("Organize bookmarks into your own collections.", "Záložky můžete uspořádat do vlastních sbírek.");
        message("Transfer bookmarks and collections to another device.",
            "Záložky i sbírky můžete přenést do jiného zařízení.");
        message("Nomadus is an unofficial Android app built by fans for the Project N.O.M.A.D. community. It is independent of the project team and has no official endorsement.",
            "Nomadus je neoficiální aplikace pro Android, kterou vytvořili fanoušci pro komunitu Project N.O.M.A.D. Vznikla nezávisle na týmu projektu a nemá jeho oficiální záštitu.");
        message("Project and contact", "Projekt a kontakt");
        message("Project on GitHub", "Projekt na GitHubu");
        message("Contact on Bluesky", "Kontakt na Bluesky");
        message("Connect to the internet to open this link.", "Pro otevření odkazu se připojte k internetu.");
        message("No browser is available to open this link.", "K otevření odkazu není dostupný žádný prohlížeč.");
        message("Settings", "Nastavení");
        message("Library", "Knihovna");
        message("Interface language", "Jazyk rozhraní");
        message("Articles and videos stay in their original language.", "Články a videa zůstanou v původním jazyce.");
        message("Connected to your library.", "Připojeno ke knihovně.");
        message("Results", "Výsledky");
        message("Browse", "Procházení");
        message("results", "výsledky");
        message("library", "knihovna");
        message("unavailable", "nedostupné");
        message("Cancelled. Nothing changed.", "Zrušeno. Nic se nezměnilo.");
        message("Export bookmarks", "Exportovat záložky");
        message("Review import", "Kontrola importu");
        message("Import complete", "Import dokončen");
        message("Current library", "Aktuální knihovna");
        message("Move your bookmarks and collections between devices using a file.",
            "Přeneste záložky a sbírky mezi zařízeními pomocí souboru.");
        message("Import bookmarks", "Importovat záložky");
        message("Downloads and reading history stay on this device.",
            "Stažené soubory a historie čtení zůstanou v tomto zařízení.");
        message("Includes unresolved bookmarks with their original sources and collections.",
            "Zahrnuje nevyřešené záložky s původními zdroji a sbírkami.");
        message("Keep this file private", "Chraňte soukromí");
        message("Anyone with the file can read titles, medicine names and saved locations. Choose a trusted folder.",
            "Každý, kdo má soubor, uvidí názvy, léky a uložená místa. Vyberte důvěryhodnou složku.");
        message("No passwords, downloads, reading history or device paths are included.",
            "Hesla, stažené soubory, historie čtení ani cesty v zařízení se neukládají.");
        message("Choose where to save", "Vybrat umístění");
        message("No bookmarks or collections changed.", "Záložky ani sbírky se nezměnily.");
        message("Choose another file", "Vybrat jiný soubor");
        message("Destination", "Cílová knihovna");
        message("Same NOMAD address", "Stejná adresa NOMAD");
        message("Different NOMAD address", "Jiná adresa NOMAD");
        message("Bookmarks added", "Přidané záložky");
        message("Collections added", "Přidané sbírky");
        message("Already saved", "Již uloženo");
        message("New collections", "Nové sbírky");
        message("Nothing new to merge. Your matches and collections stay as they are.",
            "Není co přidat. Propojení i sbírky zůstanou beze změny.");
        message("Existing bookmarks keep their collections and gain the new ones.",
            "Stávající záložky zůstávají i v původních sbírkách.");
        message("All bookmarks imported.", "Všechny záložky byly importovány.");
        message("View Saved", "Zobrazit uložené");
        message("Needs a verified label ID.", "Vyžaduje ověřený identifikátor.");
        message("All bookmarks will be imported. You can resolve unavailable or uncertain matches later in Saved.",
            "Importují se všechny záložky. Nedostupné nebo nejasné shody můžete vyřešit později v Uložených.");
        message("Add memberships to existing bookmarks.", "Přidat stávající záložky do sbírek.");
        message("Keep collections separate", "Ponechat sbírky oddělené");
        message("No media will be downloaded.", "Média se nestáhnou.");
        message("Import all bookmarks", "Importovat všechny záložky");
        message("Choose the edition you want.", "Vyberte vydání.");
        message("Link this bookmark to the selected edition? Your collections will stay the same.",
            "Propojit záložku s vybraným vydáním? Sbírky se nezmění.");
        message("Link bookmark", "Propojit záložku");
        message("Only a verified label set ID can reconnect this bookmark.",
            "Propojení vyžaduje ověřený identifikátor sady.");
        message("Choose a matching edition.", "Vyberte odpovídající vydání.");
        message("This item is missing from this library.", "Tato položka v knihovně chybí.");
        message("No file picker available.", "Výběr souboru není dostupný.");
        message("Saving…", "Ukládání…");
        message("File saved. Move it to your other device.", "Soubor uložen. Přeneste ho do druhého zařízení.");
        message("Reading bookmarks…", "Načítání záložek…");
        message("Importing…", "Importování…");
        message("Checking bookmarks…", "Kontrola záložek…");
        message("Bookmark file", "Soubor záložek");
        message("Library changed. Review again.", "Knihovna se změnila. Proveďte kontrolu znovu.");
        message("Checking availability…", "Kontrola dostupnosti…");
        message("Bookmark reconnected.", "Záložka je opět propojena.");
        message("No verified match yet. Bookmark kept.", "Zatím žádná ověřená shoda. Záložka zůstává uložena.");
        message("Couldn’t verify this item. Status unchanged. Try again.",
            "Položku se nepodařilo ověřit. Stav se nezměnil. Zkuste to znovu.");
        message("Incomplete or invalid file", "Neúplný nebo neplatný soubor");
        message("Couldn’t save file", "Soubor nelze uložit");
        message("Unsupported version", "Nepodporovaná verze");
        message("Import failed", "Import selhal");
        message("Export the bookmarks again and choose the new file.", "Znovu exportujte záložky a vyberte nový soubor.");
        message("Discard any incomplete copy and choose a writable folder.",
            "Odstraňte případnou neúplnou kopii a vyberte složku s právem zápisu.");
        message("Choose a version 1 bookmark file.", "Vyberte soubor záložek verze 1.");
        message("Check the file, connection and free space. Then choose the file again.",
            "Zkontrolujte soubor, připojení a volné místo. Pak soubor vyberte znovu.");
        message("Search in %1$s", "Hledat v %1$s");
        message("Try %1$s", "Zkuste %1$s");
        message("Play %1$s", "Přehrát %1$s");
        message("Back to %1$s", "Zpět – %1$s");
        message("Video · %1$s", "Video · %1$s");
        message("Saved place · %1$s", "Uložené místo · %1$s");
        message("Generic name · %1$s", "Generický název · %1$s");
        message("Sorted by %1$s.", "Seřazeno podle %1$s.");
        message("Titles only in %1$s.", "Pouze názvy v %1$s.");
        message("Couldn’t search %1$s.", "Nepodařilo se prohledat %1$s.");
        message("Search is still unavailable in %1$s.", "Hledání je stále nedostupné ve sbírce %1$s.");
        message("Search is unavailable in %1$s.", "Hledání není dostupné ve sbírce %1$s.");
        message("More results couldn’t be loaded from %1$s.", "Další výsledky se nepodařilo načíst ze sbírky %1$s.");
        message("More %1$s", "Další %1$s");
        message("Unavailable: %1$s", "Nedostupné: %1$s");
        message("Video and all %1$s", "Video a všechny titulky: %1$s");
        message("%1$s removed from Saved.", "%1$s – odebráno z uložených.");
        message("%1$s · On this map", "%1$s · Na této mapě");
        message("%1$d hr", "%1$d h");
        message("%1$d min", "%1$d min");
        message("%1$d sec", "%1$d s");
        message("%1$d selected", "%1$d vybráno");
        message("%1$d selected.", "%1$d vybráno.");
        message("Free up %1$s on this phone.", "Uvolnit %1$s v tomto telefonu.");
        message("Free up %1$s and try again.", "Uvolnit %1$s a zkusit znovu.");
        message("%1$.1f MB", "%1$.1f MB");
        message("%1$.1f of %2$s", "%1$.1f z %2$s");
        message("%1$s of %2$s", "%1$s z %2$s");
        message("Estimated accuracy: %1$d m", "Odhadovaná přesnost: %1$d m");
        message("Estimated accuracy: %1$s km", "Odhadovaná přesnost: %1$s km");
        message("No matches in %1$s. Try another word.", "Žádná shoda ve sbírce %1$s. Zkuste jiné slovo.");
        message("No %1$s found in the sources that responded.", "V dostupných zdrojích nebyly nalezeny žádné %1$s.");
        message("%1$s couldn’t be searched.", "%1$s nelze prohledat.");
        message("Filter (%1$d)", "Filtr (%1$d)");
        message("Status (%1$d)", "Stav (%1$d)");
        message("Continue reading, %1$s, %2$s", "Pokračovat ve čtení, %1$s, %2$s");
        message("Video options, %1$s", "Možnosti videa, %1$s");
        message("More options for %1$s", "Další možnosti pro %1$s");
        message("Edit %1$s", "Upravit %1$s");
        message("Back, %1$s", "Zpět, %1$s");
        message("%1$s. Sort by %2$s. Tap to sort by %3$s.", "%1$s. Řazení podle %2$s. Klepnutím seřadíte podle %3$s.");
        message("Lat  %1$s\nLon  %2$s", "Šířka  %1$s\nDélka  %2$s");
        message("%1$s collections returned results.", "%1$s – sbírky v těchto jazycích vrátily výsledky.");
        message("Kiwix couldn’t search the %1$d collections listed here because each contains multiple languages.",
            "Kiwix nemohl prohledat uvedené sbírky (celkem %1$d), protože každá obsahuje více jazyků.");
        message("%1$s (%2$d)", "%1$s (%2$d)");
        message("Unavailable · %1$d   Needs review · %2$d", "Nedostupné · %1$d   Vyžaduje kontrolu · %2$d");
        message("Bookmarks · %1$d     Collections · %2$d", "Záložky · %1$d     Sbírky · %2$d");
        message("Collections · %1$s", "Sbírky · %1$s");
        message("%1$s and %2$s", "%1$s a %2$s");
        message("%1$s, and %2$s", "%1$s a %2$s");
        message("Your bookmark will stay.", "Záložka zůstane zachovaná.");
        message("Some saved items are unavailable.", "Některé uložené položky nejsou dostupné.");
        message("Leave a group empty to include all.", "Prázdná skupina zahrnuje vše.");
        message("%1$s, Bookmarked", "%1$s, v záložkách");
        message("%1$s, expanded", "%1$s, rozbaleno");
        message("%1$s, collapsed", "%1$s, sbaleno");
        message("Pause %1$s", "Pozastavit %1$s");
        message("Focus on %1$s", "Zaměřit se na %1$s");
        message("Show both medicines, %1$s", "Zobrazit obě léčiva, %1$s");
        message("Still couldn’t search %1$s.", "Stále se nedaří prohledat %1$s.");
        message("%1$s including %2$s", "%1$s včetně %2$s");
        message("Copy %1$s coordinates, latitude %2$s, longitude %3$s",
            "Kopírovat souřadnice pro %1$s, zeměpisná šířka %2$s, zeměpisná délka %3$s");
        message("Copy %1$s coordinates, %2$s, latitude %3$s, longitude %4$s",
            "Kopírovat souřadnice pro %1$s, %2$s, zeměpisná šířka %3$s, zeměpisná délka %4$s");
        message("%1$s map. Use the arrow keys to pan.", "%1$s. Mapu posunete pomocí šipek.");
        message("Press Enter to use the map center.", "Stisknutím klávesy Enter použijete střed mapy.");
        message("%1$s is still unavailable.", "%1$s je stále nedostupná.");
        message("maps %1$s", "mapy %1$s");
        message("Relevance", "Relevance");
        message("A–Z", "A–Z");
        message("Z–A", "Z–A");
        message("%1$s, %2$s", "%1$s, %2$s");
        message("%1$s, %2$s, %3$s", "%1$s, %2$s, %3$s");
        message("%1$s, %2$s, Change", "%1$s, %2$s, Změnit");
        message("%1$s · %2$s", "%1$s · %2$s");
        message("%1$s %2$s", "%1$s %2$s");
        message("%1$s %2$s, %3$s", "%1$s %2$s, %3$s");
        message("More options for %1$s, %2$s", "Další možnosti pro %1$s, %2$s");
        message("Back to Library", "Zpět do knihovny");
        message("Back to Search results", "Zpět na výsledky hledání");
        message("Back to Results", "Zpět na výsledky");
        message("Original", "Original");
        message("Daylight", "Daylight");
        message("Night", "Night");

        ENGLISH.quantity(Count.TRACKS, "%1$d caption track", "%1$d caption tracks");
        CZECH.quantity(Count.TRACKS, "%1$d stopa titulků", "%1$d titulky", "%1$d stop titulků");

        ENGLISH.quantity(Count.MATCHES, "%1$d match", "%1$d matches");
        CZECH.quantity(Count.MATCHES, "%1$d výsledek", "%1$d výsledky", "%1$d výsledků");

        ENGLISH.quantity(Count.ITEMS, "%1$d item.", "%1$d items.");
        CZECH.quantity(Count.ITEMS, "%1$d položka.", "%1$d položky.", "%1$d položek.");

        ENGLISH.quantity(Count.REMOVED, "%1$d bookmark removed.", "%1$d bookmarks removed.");
        CZECH.quantity(Count.REMOVED, "%1$d záložka odebrána.", "%1$d záložky odebrány.", "%1$d záložek odebráno.");

        ENGLISH.quantity(Count.COLLECTIONS, "%1$d collection", "%1$d collections");
        CZECH.quantity(Count.COLLECTIONS, "%1$d sbírka", "%1$d sbírky", "%1$d sbírek");

        ENGLISH.quantity(Count.SKIPPED, "%1$d multilingual collection skipped", "%1$d multilingual collections skipped");
        CZECH.quantity(Count.SKIPPED, "%1$d vícejazyčná sbírka přeskočena", "%1$d vícejazyčné sbírky přeskočeny", "%1$d vícejazyčných sbírek přeskočeno");

        ENGLISH.quantity(Count.UNAVAILABLE, "%1$d collection unavailable", "%1$d collections unavailable");
        CZECH.quantity(Count.UNAVAILABLE, "%1$d sbírka nedostupná", "%1$d sbírky nedostupné", "%1$d sbírek nedostupných");

        ENGLISH.quantity(Count.NOT_SEARCHED, "%1$d collection not searched", "%1$d collections not searched");
        CZECH.quantity(Count.NOT_SEARCHED, "%1$d neprohledaná sbírka", "%1$d neprohledané sbírky", "%1$d neprohledaných sbírek");

        ENGLISH.quantity(Count.STILL_UNAVAILABLE, "%1$d collection is still unavailable.", "%1$d collections are still unavailable.");
        CZECH.quantity(Count.STILL_UNAVAILABLE, "%1$d sbírka je stále nedostupná.", "%1$d sbírky jsou stále nedostupné.", "%1$d sbírek je stále nedostupných.");

        ENGLISH.quantity(Count.MORE_RESULTS, "%1$d more result shown.", "%1$d more results shown.");
        CZECH.quantity(Count.MORE_RESULTS, "%1$d další zobrazený výsledek.", "%1$d další zobrazené výsledky.", "%1$d dalších zobrazených výsledků.");
    }
}
