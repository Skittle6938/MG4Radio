package app.mg4dash.radiodash;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Textes propres à Radio Dash (dock, favoris, scan, réception), dans la langue de la voiture. Sans Android : testable sur la JVM. */
final class Texts {
    private Texts() {}

    /**
     * Textes de Radio Dash, dans la langue de la voiture (anglais par défaut). Une ligne par langue : son code, puis les
     * 19 textes ci-dessous. Le dock (textes 0 à 5) suit MG4Dash : il n'est traduit que dans les langues de MG4Dash, et
     * reste en anglais ailleurs (null), comme le dock de MG4Dash. Les autres textes suivent toutes les langues de la radio
     * d'origine, pour ne pas mélanger deux langues sur le même écran.
     *  0 à 5 : dock (Accueil, Véhicule, Clim, Énergie, Android Auto, Paramètres) ;
     *  6 : aide sans favori ; 7 : Favoris ; 8 : Toutes les stations ; 9 : Scan ; 10 : Arrêter (le scan) ;
     *  11 : recherche en cours ; 12 : « %d trouvées » ; 13 : écoute (durée d'écoute de chaque station du scan) ;
     *  14, 15 : aide sans station connue ; 16 : « Scan terminé : %d stations » ;
     *  17 : interrupteur de la bascule automatique DAB+ → FM (en-tête des stations, en DAB+) ;
     *  18 : station DAB+ perdue, après les barres de réception du lecteur (MG4Radio #22).
     */
    static final String[][] I18N = {
            {"en", "Home", "Vehicle", "Climate", "Energy", "Android Auto", "Settings",
                    "No favourites yet: choose All stations above, then tap a star", "Favourites", "All stations", "Scan",
                    "Stop", "Searching for stations…", "%d found", "Listen",
                    "No stations known yet: press Scan to search for them",
                    "No stations known yet: choose All stations above, then press Scan", "Scan done: %d stations", "Auto FM",
                    "Not received"},
            {"fr", "Accueil", "Véhicule", "Clim", "Énergie", "Android Auto", "Paramètres",
                    "Pas encore de favori : choisissez Toutes les stations ci-dessus, puis touchez une étoile", "Favoris",
                    "Toutes les stations", "Scan", "Arrêter", "Recherche des stations…", "%d trouvées", "Écoute",
                    "Aucune station connue pour l'instant : touchez Scan pour les chercher",
                    "Aucune station connue pour l'instant : choisissez Toutes les stations ci-dessus, puis touchez Scan",
                    "Scan terminé : %d stations", "Bascule FM", "Non reçue"},
            {"de", "Start", "Fahrzeug", "Klima", "Energie", "Android Auto", "Einstellungen",
                    "Noch keine Favoriten: oben Alle Sender wählen, dann einen Stern antippen", "Favoriten", "Alle Sender",
                    "Suchlauf", "Stopp", "Sendersuche…", "%d gefunden", "Hören",
                    "Noch keine Sender bekannt: Suchlauf antippen, um danach zu suchen",
                    "Noch keine Sender bekannt: oben Alle Sender wählen, dann Suchlauf antippen",
                    "Suchlauf beendet: %d Sender", "Auto-UKW", "Kein Empfang"},
            {"es", "Inicio", "Vehículo", "Clima", "Energía", "Android Auto", "Ajustes",
                    "Aún no hay favoritos: elija Todas las emisoras arriba y toque una estrella", "Favoritos",
                    "Todas las emisoras", "Buscar", "Detener", "Buscando emisoras…", "%d encontradas", "Escucha",
                    "Aún no hay emisoras conocidas: toque Buscar para encontrarlas",
                    "Aún no hay emisoras conocidas: elija Todas las emisoras arriba y toque Buscar",
                    "Búsqueda terminada: %d emisoras", "FM auto", "Sin recepción"},
            {"it", "Home", "Veicolo", "Clima", "Energia", "Android Auto", "Impostazioni",
                    "Nessun preferito: scegli Tutte le stazioni qui sopra, poi tocca una stella", "Preferiti",
                    "Tutte le stazioni", "Scansione", "Ferma", "Ricerca stazioni…", "%d trovate", "Ascolto",
                    "Nessuna stazione ancora nota: tocca Scansione per cercarle",
                    "Nessuna stazione ancora nota: scegli Tutte le stazioni qui sopra, poi tocca Scansione",
                    "Scansione finita: %d stazioni", "FM auto", "Non ricevuta"},
            {"nl", "Start", "Voertuig", "Klimaat", "Energie", "Android Auto", "Instellingen",
                    "Nog geen favorieten: kies hierboven Alle zenders en tik op een ster", "Favorieten", "Alle zenders",
                    "Scannen", "Stoppen", "Zenders zoeken…", "%d gevonden", "Luisteren",
                    "Nog geen zenders bekend: tik op Scannen om ze te zoeken",
                    "Nog geen zenders bekend: kies hierboven Alle zenders en tik op Scannen", "Scan klaar: %d zenders",
                    "Auto FM", "Geen ontvangst"},
            {"cs", "Domů", "Vozidlo", "Klimatizace", "Energie", "Android Auto", "Nastavení",
                    "Zatím žádné oblíbené: nahoře zvolte Všechny stanice a pak klepněte na hvězdičku", "Oblíbené",
                    "Všechny stanice", "Hledat", "Zastavit", "Hledání stanic…", "Nalezeno: %d", "Poslech",
                    "Zatím nejsou známé žádné stanice: klepněte na Hledat a vyhledejte je",
                    "Zatím nejsou známé žádné stanice: nahoře zvolte Všechny stanice a pak klepněte na Hledat",
                    "Hledání dokončeno, stanice: %d", "Auto FM", "Bez příjmu"},
            {"tr", "Ana ekran", "Araç", "Klima", "Enerji", "Android Auto", "Ayarlar",
                    "Henüz favori yok: yukarıdan Tüm istasyonlar'ı seçin, ardından bir yıldıza dokunun", "Favoriler",
                    "Tüm istasyonlar", "Tara", "Durdur", "İstasyonlar aranıyor…", "%d bulundu", "Dinleme",
                    "Henüz bilinen istasyon yok: aramak için Tara'ya dokunun",
                    "Henüz bilinen istasyon yok: yukarıdan Tüm istasyonlar'ı seçin, ardından Tara'ya dokunun",
                    "Tarama tamamlandı: %d istasyon", "Otomatik FM", "Alınamıyor"},
            {"ar", null, null, null, null, null, null, "لا توجد مفضلة بعد: اختر «كل المحطات» في الأعلى، ثم المس نجمة",
                    "المفضلة", "كل المحطات", "مسح", "إيقاف", "جارٍ البحث عن المحطات…", "تم العثور على %d", "الاستماع",
                    "لا توجد محطات معروفة بعد: المس «مسح» للبحث عنها",
                    "لا توجد محطات معروفة بعد: اختر «كل المحطات» في الأعلى، ثم المس «مسح»", "اكتمل المسح، عدد المحطات: %d",
                    "FM تلقائي", "لا يوجد استقبال"},
            {"bg", null, null, null, null, null, null,
                    "Все още няма любими: изберете „Всички станции“ по-горе, след това докоснете звезда", "Любими",
                    "Всички станции", "Сканиране", "Стоп", "Търсене на станции…", "Намерени: %d", "Слушане",
                    "Все още няма известни станции: докоснете „Сканиране“, за да ги потърсите",
                    "Все още няма известни станции: изберете „Всички станции“ по-горе, след това докоснете „Сканиране“",
                    "Сканирането приключи, станции: %d", "Авто FM", "Няма приемане"},
            {"da", null, null, null, null, null, null,
                    "Ingen favoritter endnu: vælg Alle stationer ovenfor, og tryk derefter på en stjerne", "Favoritter",
                    "Alle stationer", "Søg", "Stop", "Søger efter stationer…", "%d fundet", "Lyt",
                    "Ingen kendte stationer endnu: tryk på Søg for at finde dem",
                    "Ingen kendte stationer endnu: vælg Alle stationer ovenfor, og tryk derefter på Søg",
                    "Søgning færdig, stationer: %d", "Auto-FM", "Ingen modtagelse"},
            {"el", null, null, null, null, null, null,
                    "Δεν υπάρχουν ακόμη αγαπημένα: επιλέξτε Όλοι οι σταθμοί παραπάνω και πατήστε ένα αστέρι", "Αγαπημένα",
                    "Όλοι οι σταθμοί", "Σάρωση", "Διακοπή", "Αναζήτηση σταθμών…", "Βρέθηκαν: %d", "Ακρόαση",
                    "Δεν υπάρχουν ακόμη γνωστοί σταθμοί: πατήστε Σάρωση για να τους βρείτε",
                    "Δεν υπάρχουν ακόμη γνωστοί σταθμοί: επιλέξτε Όλοι οι σταθμοί παραπάνω και πατήστε Σάρωση",
                    "Η σάρωση ολοκληρώθηκε, σταθμοί: %d", "Αυτόματο FM", "Χωρίς λήψη"},
            {"et", null, null, null, null, null, null, "Lemmikuid veel pole: vali ülalt Kõik jaamad ja puuduta tärni",
                    "Lemmikud", "Kõik jaamad", "Skanni", "Peata", "Jaamade otsimine…", "Leitud: %d", "Kuulamine",
                    "Tuntud jaamu veel pole: puuduta Skanni, et neid otsida",
                    "Tuntud jaamu veel pole: vali ülalt Kõik jaamad ja puuduta Skanni", "Skannimine lõpetatud, jaamu: %d",
                    "Auto-FM", "Vastuvõtt puudub"},
            {"fi", null, null, null, null, null, null, "Ei vielä suosikkeja: valitse yltä Kaikki asemat ja napauta tähteä",
                    "Suosikit", "Kaikki asemat", "Skannaa", "Lopeta", "Etsitään asemia…", "Löydetty: %d", "Kuuntelu",
                    "Asemia ei vielä tunneta: hae niitä napauttamalla Skannaa",
                    "Asemia ei vielä tunneta: valitse yltä Kaikki asemat ja napauta Skannaa", "Skannaus valmis, asemia: %d",
                    "Auto-FM", "Ei vastaanottoa"},
            {"hr", null, null, null, null, null, null,
                    "Još nema omiljenih: gore odaberite Sve postaje, zatim dodirnite zvjezdicu", "Omiljeni", "Sve postaje",
                    "Skeniraj", "Zaustavi", "Traženje postaja…", "Pronađeno: %d", "Slušanje",
                    "Još nema poznatih postaja: dodirnite Skeniraj da biste ih potražili",
                    "Još nema poznatih postaja: gore odaberite Sve postaje, zatim dodirnite Skeniraj",
                    "Skeniranje završeno, postaja: %d", "Auto FM", "Nema prijema"},
            {"hu", null, null, null, null, null, null,
                    "Még nincsenek kedvencek: fent válassza az Összes állomás lehetőséget, majd érintsen meg egy csillagot",
                    "Kedvencek", "Összes állomás", "Keresés", "Leállítás", "Állomások keresése…", "%d találat", "Hallgatás",
                    "Még nincs ismert állomás: érintse meg a Keresés gombot a kereséshez",
                    "Még nincs ismert állomás: fent válassza az Összes állomás lehetőséget, majd érintse meg a Keresés gombot",
                    "Keresés kész: %d állomás", "Auto FM", "Nincs vétel"},
            {"iw", null, null, null, null, null, null, "אין עדיין מועדפים: בחרו למעלה “כל התחנות” ואז הקישו על כוכב",
                    "מועדפים", "כל התחנות", "סריקה", "עצור", "מחפש תחנות…", "נמצאו %d", "האזנה",
                    "אין עדיין תחנות מוכרות: הקישו על “סריקה” כדי לחפש אותן",
                    "אין עדיין תחנות מוכרות: בחרו למעלה “כל התחנות” ואז הקישו על “סריקה”", "הסריקה הסתיימה, תחנות: %d",
                    "FM אוטומטי", "אין קליטה"},
            {"lt", null, null, null, null, null, null,
                    "Mėgstamiausių dar nėra: viršuje pasirinkite Visos stotys, tada palieskite žvaigždutę", "Mėgstamiausi",
                    "Visos stotys", "Skenuoti", "Stabdyti", "Ieškoma stočių…", "Rasta: %d", "Klausymas",
                    "Stočių dar nėra: palieskite Skenuoti, kad jų ieškotumėte",
                    "Stočių dar nėra: viršuje pasirinkite Visos stotys, tada palieskite Skenuoti",
                    "Skenavimas baigtas, stočių: %d", "Auto FM", "Nepriimama"},
            {"lv", null, null, null, null, null, null,
                    "Iecienīto vēl nav: augšā izvēlieties Visas stacijas, pēc tam pieskarieties zvaigznītei", "Iecienītie",
                    "Visas stacijas", "Skenēt", "Apturēt", "Meklē stacijas…", "Atrastas: %d", "Klausīšanās",
                    "Vēl nav zināmu staciju: pieskarieties Skenēt, lai tās meklētu",
                    "Vēl nav zināmu staciju: augšā izvēlieties Visas stacijas, pēc tam pieskarieties Skenēt",
                    "Skenēšana pabeigta, stacijas: %d", "Auto FM", "Nav uztveršanas"},
            {"nb", null, null, null, null, null, null,
                    "Ingen favoritter ennå: velg Alle stasjoner ovenfor, og trykk deretter på en stjerne", "Favoritter",
                    "Alle stasjoner", "Søk", "Stopp", "Søker etter stasjoner…", "%d funnet", "Lytting",
                    "Ingen kjente stasjoner ennå: trykk på Søk for å finne dem",
                    "Ingen kjente stasjoner ennå: velg Alle stasjoner ovenfor, og trykk deretter på Søk",
                    "Søk fullført, stasjoner: %d", "Auto-FM", "Ingen mottak"},
            {"pl", null, null, null, null, null, null,
                    "Brak ulubionych: wybierz powyżej Wszystkie stacje, a następnie dotknij gwiazdki", "Ulubione",
                    "Wszystkie stacje", "Skanuj", "Zatrzymaj", "Wyszukiwanie stacji…", "Znaleziono: %d", "Słuchanie",
                    "Brak znanych stacji: dotknij Skanuj, aby je wyszukać",
                    "Brak znanych stacji: wybierz powyżej Wszystkie stacje, a następnie dotknij Skanuj",
                    "Skanowanie zakończone, stacje: %d", "Auto FM", "Brak odbioru"},
            {"pt", null, null, null, null, null, null,
                    "Ainda sem favoritos: escolha Todas as estações acima e toque numa estrela", "Favoritos",
                    "Todas as estações", "Pesquisar", "Parar", "A procurar estações…", "%d encontradas", "Escuta",
                    "Ainda não há estações conhecidas: toque em Pesquisar para as procurar",
                    "Ainda não há estações conhecidas: escolha Todas as estações acima e toque em Pesquisar",
                    "Pesquisa concluída, estações: %d", "FM auto", "Sem receção"},
            {"pt-BR", null, null, null, null, null, null,
                    "Ainda sem favoritos: escolha Todas as estações acima e toque em uma estrela", "Favoritos",
                    "Todas as estações", "Buscar", "Parar", "Procurando estações…", "%d encontradas", "Escuta",
                    "Ainda não há estações conhecidas: toque em Buscar para procurá-las",
                    "Ainda não há estações conhecidas: escolha Todas as estações acima e toque em Buscar",
                    "Busca concluída, estações: %d", "FM auto", "Sem recepção"},
            {"ro", null, null, null, null, null, null,
                    "Încă nu există favorite: alegeți Toate stațiile mai sus, apoi atingeți o stea", "Favorite",
                    "Toate stațiile", "Scanare", "Oprește", "Se caută stații…", "Găsite: %d", "Ascultare",
                    "Încă nu există stații cunoscute: atingeți Scanare pentru a le căuta",
                    "Încă nu există stații cunoscute: alegeți Toate stațiile mai sus, apoi atingeți Scanare",
                    "Scanare terminată, stații: %d", "FM automat", "Fără recepție"},
            {"ru", null, null, null, null, null, null,
                    "Избранного пока нет: выберите выше «Все станции», затем нажмите на звёздочку", "Избранное",
                    "Все станции", "Поиск", "Стоп", "Поиск станций…", "Найдено: %d", "Слушать",
                    "Станций пока нет: нажмите «Поиск», чтобы найти их",
                    "Станций пока нет: выберите выше «Все станции», затем нажмите «Поиск»", "Поиск завершён, станций: %d",
                    "Авто FM", "Нет приёма"},
            {"sk", null, null, null, null, null, null,
                    "Zatiaľ žiadne obľúbené: hore vyberte Všetky stanice a potom ťuknite na hviezdičku", "Obľúbené",
                    "Všetky stanice", "Hľadať", "Zastaviť", "Hľadajú sa stanice…", "Nájdené: %d", "Počúvanie",
                    "Zatiaľ nie sú známe žiadne stanice: ťuknite na Hľadať a vyhľadajte ich",
                    "Zatiaľ nie sú známe žiadne stanice: hore vyberte Všetky stanice a potom ťuknite na Hľadať",
                    "Hľadanie dokončené, stanice: %d", "Auto FM", "Bez príjmu"},
            {"sl", null, null, null, null, null, null,
                    "Priljubljenih še ni: zgoraj izberite Vse postaje in se nato dotaknite zvezdice", "Priljubljene",
                    "Vse postaje", "Iskanje", "Ustavi", "Iskanje postaj…", "Najdeno: %d", "Poslušanje",
                    "Znanih postaj še ni: dotaknite se gumba Iskanje, da jih poiščete",
                    "Znanih postaj še ni: zgoraj izberite Vse postaje in se nato dotaknite gumba Iskanje",
                    "Iskanje končano, postaje: %d", "Samodejni FM", "Ni sprejema"},
            {"sr", null, null, null, null, null, null,
                    "Još nema omiljenih: gore izaberite Sve stanice, zatim dodirnite zvezdicu", "Omiljeni", "Sve stanice",
                    "Skeniraj", "Zaustavi", "Traženje stanica…", "Pronađeno: %d", "Slušanje",
                    "Još nema poznatih stanica: dodirnite Skeniraj da biste ih potražili",
                    "Još nema poznatih stanica: gore izaberite Sve stanice, zatim dodirnite Skeniraj",
                    "Skeniranje završeno, stanica: %d", "Auto FM", "Nema prijema"},
            {"sv", null, null, null, null, null, null,
                    "Inga favoriter än: välj Alla stationer ovan och tryck sedan på en stjärna", "Favoriter",
                    "Alla stationer", "Sök", "Stoppa", "Söker efter stationer…", "%d hittade", "Lyssning",
                    "Inga kända stationer än: tryck på Sök för att hitta dem",
                    "Inga kända stationer än: välj Alla stationer ovan och tryck sedan på Sök", "Sökning klar, stationer: %d",
                    "Auto-FM", "Ingen mottagning"},
            {"th", null, null, null, null, null, null, "ยังไม่มีรายการโปรด: เลือก สถานีทั้งหมด ด้านบน แล้วแตะดาว",
                    "รายการโปรด", "สถานีทั้งหมด", "สแกน", "หยุด", "กำลังค้นหาสถานี…", "พบ %d สถานี", "ฟัง",
                    "ยังไม่มีสถานีที่รู้จัก: แตะ สแกน เพื่อค้นหา",
                    "ยังไม่มีสถานีที่รู้จัก: เลือก สถานีทั้งหมด ด้านบน แล้วแตะ สแกน", "สแกนเสร็จแล้ว: %d สถานี",
                    "FM อัตโนมัติ", "ไม่มีสัญญาณ"},
            {"uk", null, null, null, null, null, null,
                    "Улюблених ще немає: виберіть угорі «Усі станції», потім торкніться зірочки", "Улюблені", "Усі станції",
                    "Пошук", "Стоп", "Пошук станцій…", "Знайдено: %d", "Слухати",
                    "Станцій ще немає: торкніться «Пошук», щоб знайти їх",
                    "Станцій ще немає: виберіть угорі «Усі станції», потім торкніться «Пошук»",
                    "Пошук завершено, станцій: %d", "Авто FM", "Немає прийому"},
            {"vi", null, null, null, null, null, null,
                    "Chưa có mục yêu thích: chọn Tất cả các trạm ở trên, rồi chạm vào một ngôi sao", "Yêu thích",
                    "Tất cả các trạm", "Quét", "Dừng", "Đang tìm trạm…", "Đã tìm thấy %d", "Nghe",
                    "Chưa có trạm nào: chạm vào Quét để tìm",
                    "Chưa có trạm nào: chọn Tất cả các trạm ở trên, rồi chạm vào Quét", "Đã quét xong: %d trạm", "FM tự động",
                    "Không thu được"},
            {"zh-Hans", null, null, null, null, null, null, "还没有收藏电台：请先在上方选择“全部电台”，再点星标", "收藏电台", "全部电台", "搜台", "停止",
                    "正在搜索电台…", "已找到 %d 个", "收听", "还没有已知电台：点“搜台”进行搜索", "还没有已知电台：请先在上方选择“全部电台”，再点“搜台”", "搜台完成：%d 个电台",
                    "自动切换 FM", "无法接收"},
            {"zh-Hant", null, null, null, null, null, null, "尚無儲存電台：請先在上方選擇「全部電台」，再點星號", "儲存電台", "全部電台", "搜台", "停止",
                    "正在搜尋電台…", "已找到 %d 個", "收聽", "尚無已知電台：點「搜台」進行搜尋", "尚無已知電台：請先在上方選擇「全部電台」，再點「搜台」", "搜台完成：%d 個電台", "自動切換 FM",
                    "無法接收"},
    };

    private static final Map<String, String[]> BY_LANGUAGE = new HashMap<>();
    static {
        for (String[] row : I18N) BY_LANGUAGE.put(row[0], row);
    }

    /** Texte i dans la langue l ; anglais si la langue n'est pas traduite, ou pour le dock hors des langues de MG4Dash. */
    static String tr(Locale l, int i) {
        String[] row = BY_LANGUAGE.get(language(l));
        String s = row != null ? row[i + 1] : null;
        return s != null ? s : I18N[0][i + 1];
    }

    /** Ligne de I18N pour une langue : hébreu « iw » (code d'Android), norvégien « nb », chinois simplifié ou traditionnel. */
    static String language(Locale l) {
        String lang = l.getLanguage(), country = l.getCountry();
        switch (lang) {
            case "he": return "iw";
            case "no": case "nn": return "nb";
            case "pt": return "BR".equals(country) ? "pt-BR" : "pt";
            case "zh": return "Hant".equals(l.getScript()) || "TW".equals(country) || "HK".equals(country) || "MO".equals(country)
                    ? "zh-Hant" : "zh-Hans";
            default: return lang;
        }
    }
}
