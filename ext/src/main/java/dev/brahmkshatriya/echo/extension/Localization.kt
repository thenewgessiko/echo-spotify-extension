package dev.brahmkshatriya.echo.extension

import java.util.Locale

/** Translations for extension-owned labels; never translate media names or API IDs. */
internal object Localization {
    private val languages = listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")
    private val translations = mapOf(
        "Friday new releases" to listOf("Nuove uscite del venerdì", "Nouveautés du vendredi", "Novedades del viernes", "Freitagsneuheiten", "Novidades de sexta-feira", "Новинки пятницы", "Piątkowe premiery", "Cuma yeni çıkanlar", "金曜日の新譜", "周五新歌", "금요일 신곡", "إصدارات الجمعة الجديدة"),
        "Hide podcasts from Home" to listOf("Nascondi podcast dalla Home", "Masquer les podcasts de l’accueil", "Ocultar podcasts de Inicio", "Podcasts auf der Startseite ausblenden", "Ocultar podcasts da página inicial", "Скрывать подкасты на главной", "Ukryj podcasty na stronie głównej", "Ana sayfada podcastleri gizle", "ホームのポッドキャストを非表示", "在首页隐藏播客", "홈에서 팟캐스트 숨기기", "إخفاء البودكاست من الصفحة الرئيسية"),
        "Hide audiobooks from Home" to listOf("Nascondi audiolibri dalla Home", "Masquer les livres audio de l’accueil", "Ocultar audiolibros de Inicio", "Hörbücher auf der Startseite ausblenden", "Ocultar audiolivros da página inicial", "Скрывать аудиокниги на главной", "Ukryj audiobooki na stronie głównej", "Ana sayfada sesli kitapları gizle", "ホームのオーディオブックを非表示", "在首页隐藏有声书", "홈에서 오디오북 숨기기", "إخفاء الكتب الصوتية من الصفحة الرئيسية"),
        "Hide podcast shows and episodes only in Home" to listOf("Nasconde programmi ed episodi dei podcast solo nella Home", "Masquer les émissions et épisodes de podcasts uniquement dans l’accueil", "Ocultar programas y episodios de podcasts solo en Inicio", "Podcast-Sendungen und Folgen nur auf der Startseite ausblenden", "Ocultar programas e episódios de podcasts apenas na página inicial", "Скрывать шоу и эпизоды подкастов только на главной", "Ukryj programy i odcinki podcastów tylko na stronie głównej", "Podcast programlarını ve bölümlerini yalnızca ana sayfada gizle", "ホームでのみポッドキャスト番組とエピソードを非表示にする", "仅在首页隐藏播客节目和单集", "홈에서만 팟캐스트 프로그램과 에피소드 숨기기", "إخفاء برامج البودكاست وحلقاته في الصفحة الرئيسية فقط"),
        "Hide audiobooks and chapters only in Home" to listOf("Nasconde audiolibri e capitoli solo nella Home", "Masquer les livres audio et chapitres uniquement dans l’accueil", "Ocultar audiolibros y capítulos solo en Inicio", "Hörbücher und Kapitel nur auf der Startseite ausblenden", "Ocultar audiolivros e capítulos apenas na página inicial", "Скрывать аудиокниги и главы только на главной", "Ukryj audiobooki i rozdziały tylko na stronie głównej", "Sesli kitapları ve bölümlerini yalnızca ana sayfada gizle", "ホームでのみオーディオブックとチャプターを非表示にする", "仅在首页隐藏有声书和章节", "홈에서만 오디오북과 챕터 숨기기", "إخفاء الكتب الصوتية وفصولها في الصفحة الرئيسية فقط"),
        "Diagnostic Mode (DEV)" to listOf("Modalità diagnostica (DEV)", "Mode diagnostic (DEV)", "Modo de diagnóstico (DEV)", "Diagnosemodus (DEV)", "Modo de diagnóstico (DEV)", "Режим диагностики (DEV)", "Tryb diagnostyczny (DEV)", "Tanılama modu (DEV)", "診断モード (DEV)", "诊断模式 (DEV)", "진단 모드 (DEV)", "وضع التشخيص (DEV)"),
        "Log API requests, timing, retries and errors" to listOf("Registra richieste API, tempi, tentativi ed errori", "Journaliser les requêtes API, les durées, les tentatives et les erreurs", "Registrar solicitudes API, tiempos, reintentos y errores", "API-Anfragen, Zeiten, Wiederholungen und Fehler protokollieren", "Registar pedidos API, tempos, tentativas e erros", "Записывать запросы API, время, повторы и ошибки", "Rejestruj zapytania API, czas, ponowienia i błędy", "API isteklerini, süreleri, yeniden denemeleri ve hataları kaydet", "API リクエスト、時間、再試行、エラーを記録", "记录 API 请求、耗时、重试和错误", "API 요청, 소요 시간, 재시도 및 오류 기록", "تسجيل طلبات API والمدد وإعادة المحاولة والأخطاء"),
        "Diagnostic Report" to listOf("Report diagnostico", "Rapport de diagnostic", "Informe de diagnóstico", "Diagnosebericht", "Relatório de diagnóstico", "Отчёт диагностики", "Raport diagnostyczny", "Tanılama raporu", "診断レポート", "诊断报告", "진단 보고서", "تقرير التشخيص"),
        "Open, select all and copy diagnostic logs." to listOf("Apri, seleziona tutto e copia i log diagnostici.", "Ouvrir, tout sélectionner et copier les journaux.", "Abre, selecciona todo y copia los registros.", "Öffnen, alles auswählen und Diagnoseprotokolle kopieren.", "Abra, selecione tudo e copie os registos.", "Откройте, выделите всё и скопируйте журналы.", "Otwórz, zaznacz wszystko i skopiuj logi.", "Aç, tümünü seç ve tanılama kayıtlarını kopyala.", "開いてすべて選択し、診断ログをコピーします。", "打开、全选并复制诊断日志。", "열어서 모두 선택한 뒤 진단 로그를 복사하세요.", "افتح وحدد الكل وانسخ سجلات التشخيص."),
        "All" to listOf("Tutto", "Tout", "Todo", "Alle", "Tudo", "Все", "Wszystko", "Tümü", "すべて", "全部", "전체", "الكل"),
        "You" to listOf("Tu", "Vous", "Tú", "Du", "Você", "Вы", "Ty", "Sen", "あなた", "你", "나", "أنت"),
        "Show Canvas" to listOf("Mostra Canvas", "Afficher Canvas", "Mostrar Canvas", "Canvas anzeigen", "Mostrar Canvas", "Показывать Canvas", "Pokaż Canvas", "Canvas göster", "Canvas を表示", "显示 Canvas", "Canvas 표시", "عرض Canvas"),
        "Whether to show background video canvas in songs" to listOf("Mostra i video Canvas di sfondo nei brani", "Afficher les vidéos Canvas en arrière-plan des titres", "Mostrar los vídeos Canvas de fondo en las canciones", "Canvas-Hintergrundvideos bei Titeln anzeigen", "Mostrar vídeos Canvas de fundo nas faixas", "Показывать фоновые видео Canvas в треках", "Wyświetlaj filmy Canvas w tle utworów", "Şarkılarda arka plan Canvas videolarını göster", "曲の背景に Canvas 動画を表示します", "在歌曲中显示 Canvas 背景视频", "곡에 Canvas 배경 영상 표시", "عرض فيديوهات Canvas في خلفية الأغاني"),
        "Crop Covers" to listOf("Ritaglia copertine", "Recadrer les images", "Recortar portadas", "Cover zuschneiden", "Recortar capas", "Обрезать обложки", "Przycinaj okładki", "Kapakları kırp", "カバー画像を切り抜く", "裁剪封面", "커버 자르기", "اقتصاص الأغلفة"),
        "Whether to crop artist and users images to fill the whole circle" to listOf("Ritaglia le immagini di artisti e utenti per riempire il cerchio", "Recadrer les images des artistes et utilisateurs pour remplir le cercle", "Recortar las imágenes de artistas y usuarios para llenar el círculo", "Bilder von Künstlern und Nutzern kreisfüllend zuschneiden", "Recortar imagens de artistas e usuários para preencher o círculo", "Обрезать изображения исполнителей и пользователей по кругу", "Przycinaj zdjęcia artystów i użytkowników do pełnego koła", "Sanatçı ve kullanıcı görsellerini daireyi dolduracak şekilde kırp", "アーティストとユーザーの画像を円いっぱいに切り抜きます", "裁剪艺人和用户图片以填满圆形区域", "아티스트 및 사용자 이미지를 원형 영역에 맞게 자르기", "اقتصاص صور الفنانين والمستخدمين لملء الدائرة"),
        "More like this" to listOf("Altri simili", "Plus de titres similaires", "Más como esto", "Mehr davon", "Mais como este", "Похожие треки", "Więcej podobnych", "Buna benzer", "似ている曲", "更多相似内容", "비슷한 콘텐츠", "المزيد مثل هذا"),
        "More Playlists like this" to listOf("Altre playlist simili", "Autres playlists similaires", "Más playlists similares", "Ähnliche Playlists", "Mais playlists semelhantes", "Похожие плейлисты", "Więcej podobnych playlist", "Benzer çalma listeleri", "似ているプレイリスト", "更多相似歌单", "비슷한 플레이리스트", "المزيد من قوائم التشغيل المشابهة"),
        "Top Artist" to listOf("Artisti più ascoltati", "Artistes les plus écoutés", "Artistas más escuchados", "Top-Künstler", "Artistas mais ouvidos", "Любимые исполнители", "Najczęściej słuchani artyści", "En çok dinlenen sanatçılar", "よく聴くアーティスト", "常听艺人", "많이 들은 아티스트", "الفنانون الأكثر استماعًا"),
        "Top Tracks" to listOf("Brani più ascoltati", "Titres populaires", "Canciones más escuchadas", "Top-Titel", "Faixas mais ouvidas", "Популярные треки", "Najpopularniejsze utwory", "En çok dinlenen şarkılar", "人気の曲", "热门歌曲", "인기 곡", "الأغاني الأكثر استماعًا"),
        "Followers" to listOf("Follower", "Abonnés", "Seguidores", "Follower", "Seguidores", "Подписчики", "Obserwujący", "Takipçiler", "フォロワー", "粉丝", "팔로워", "المتابعون"),
        "Following" to listOf("Seguiti", "Abonnements", "Siguiendo", "Gefolgt", "Seguindo", "Подписки", "Obserwowani", "Takip edilenler", "フォロー中", "关注", "팔로잉", "أتابعهم"),
        "What's on your mind?" to listOf("Cosa ti va di ascoltare?", "Qu'avez-vous envie d'écouter ?", "¿Qué te apetece escuchar?", "Worauf hast du Lust?", "O que você quer ouvir?", "Что хотите послушать?", "Czego chcesz posłuchać?", "Ne dinlemek istersin?", "何を聴きたいですか？", "想听点什么？", "무엇을 듣고 싶으세요?", "ماذا تريد أن تستمع إليه؟"),
        "Podcast" to listOf("Podcast", "Podcast", "Pódcast", "Podcast", "Podcast", "Подкаст", "Podcast", "Podcast", "ポッドキャスト", "播客", "팟캐스트", "بودكاست"),
        "Audiobook" to listOf("Audiolibro", "Livre audio", "Audiolibro", "Hörbuch", "Audiolivro", "Аудиокнига", "Audiobook", "Sesli kitap", "オーディオブック", "有声书", "오디오북", "كتاب صوتي"),
        "Popular Albums" to listOf("Album popolari", "Albums populaires", "Álbumes populares", "Beliebte Alben", "Álbuns populares", "Популярные альбомы", "Popularne albumy", "Popüler albümler", "人気のアルバム", "热门专辑", "인기 앨범", "الألبومات الرائجة"),
        "Featuring {name}" to listOf("Con {name}", "Avec {name}", "Con {name}", "Mit {name}", "Com {name}", "С участием {name}", "Z udziałem {name}", "{name} ile", "{name} が参加", "{name} 参与", "{name} 참여", "بمشاركة {name}"),
        "Albums" to listOf("Album", "Albums", "Álbumes", "Alben", "Álbuns", "Альбомы", "Albumy", "Albümler", "アルバム", "专辑", "앨범", "الألبومات"),
        "Singles" to listOf("Singoli", "Singles", "Sencillos", "Singles", "Singles", "Синглы", "Single", "Single'lar", "シングル", "单曲", "싱글", "الأغاني المنفردة"),
        "Compilations" to listOf("Raccolte", "Compilations", "Recopilaciones", "Compilations", "Coletâneas", "Сборники", "Kompilacje", "Derlemeler", "コンピレーション", "合辑", "컴필레이션", "الألبومات التجميعية"),
        "Playlists" to listOf("Playlist", "Playlists", "Playlists", "Playlists", "Playlists", "Плейлисты", "Playlisty", "Çalma listeleri", "プレイリスト", "歌单", "플레이리스트", "قوائم التشغيل"),
        "Appears On" to listOf("Compare in", "Apparaît dans", "Aparece en", "Mitgewirkt auf", "Participações", "Участие в альбомах", "Występuje na", "Yer aldığı albümler", "参加作品", "参与作品", "참여 앨범", "يظهر في"),
        "Discovered On" to listOf("Scoperto in", "Découvert dans", "Descubierto en", "Entdeckt auf", "Descoberto em", "Открыт в", "Odkryty w", "Keşfedildiği listeler", "発見されたプレイリスト", "发现于", "발견된 플레이리스트", "تم اكتشافه في"),
        "Artist" to listOf("Artista", "Artiste", "Artista", "Künstler", "Artista", "Исполнитель", "Artysta", "Sanatçı", "アーティスト", "艺人", "아티스트", "فنان"),
        "Liked Songs" to listOf("Brani che ti piacciono", "Titres likés", "Canciones que te gustan", "Lieblingssongs", "Músicas curtidas", "Любимые треки", "Polubione utwory", "Beğenilen şarkılar", "お気に入りの曲", "喜欢的歌曲", "좋아요 표시한 곡", "الأغاني التي أعجبتك"),
        "User" to listOf("Utente", "Utilisateur", "Usuario", "Nutzer", "Usuário", "Пользователь", "Użytkownik", "Kullanıcı", "ユーザー", "用户", "사용자", "مستخدم"),
        "Songs" to listOf("Brani", "Titres", "Canciones", "Songs", "Músicas", "Песни", "Utwory", "Şarkılar", "曲", "歌曲", "곡", "الأغاني"),
        "Featured" to listOf("In evidenza", "À la une", "Destacado", "Empfohlen", "Em destaque", "Рекомендуемое", "Wyróżnione", "Öne çıkanlar", "注目", "精选", "추천", "مميز"),
        "Artists" to listOf("Artisti", "Artistes", "Artistas", "Künstler", "Artistas", "Исполнители", "Artyści", "Sanatçılar", "アーティスト", "艺人", "아티스트", "الفنانون"),
        "Podcasts" to listOf("Podcast", "Podcasts", "Pódcasts", "Podcasts", "Podcasts", "Подкасты", "Podcasty", "Podcastler", "ポッドキャスト", "播客", "팟캐스트", "البودكاست"),
        "Episodes" to listOf("Episodi", "Épisodes", "Episodios", "Folgen", "Episódios", "Эпизоды", "Odcinki", "Bölümler", "エピソード", "单集", "에피소드", "الحلقات"),
        "Users" to listOf("Utenti", "Utilisateurs", "Usuarios", "Nutzer", "Usuários", "Пользователи", "Użytkownicy", "Kullanıcılar", "ユーザー", "用户", "사용자", "المستخدمون"),
        "Genres" to listOf("Generi", "Genres", "Géneros", "Genres", "Gêneros", "Жанры", "Gatunki", "Türler", "ジャンル", "流派", "장르", "الأنواع"),
        "Public Playlists" to listOf("Playlist pubbliche", "Playlists publiques", "Playlists públicas", "Öffentliche Playlists", "Playlists públicas", "Публичные плейлисты", "Publiczne playlisty", "Herkese açık çalma listeleri", "公開プレイリスト", "公开歌单", "공개 플레이리스트", "قوائم التشغيل العامة"),
        "Total Public Playlists Count : {count}" to listOf("Playlist pubbliche totali: {count}", "Nombre de playlists publiques : {count}", "Total de playlists públicas: {count}", "Anzahl öffentlicher Playlists: {count}", "Total de playlists públicas: {count}", "Всего публичных плейлистов: {count}", "Liczba publicznych playlist: {count}", "Herkese açık çalma listesi sayısı: {count}", "公開プレイリスト数：{count}", "公开歌单总数：{count}", "공개 플레이리스트 수: {count}", "إجمالي قوائم التشغيل العامة: {count}"),
        "Tracks" to listOf("Brani", "Titres", "Canciones", "Titel", "Faixas", "Треки", "Utwory", "Şarkılar", "曲", "歌曲", "곡", "الأغاني"),
        "Audiobooks" to listOf("Audiolibri", "Livres audio", "Audiolibros", "Hörbücher", "Audiolivros", "Аудиокниги", "Audiobooki", "Sesli kitaplar", "オーディオブック", "有声书", "오디오북", "الكتب الصوتية"),
        "Folders" to listOf("Cartelle", "Dossiers", "Carpetas", "Ordner", "Pastas", "Папки", "Foldery", "Klasörler", "フォルダ", "文件夹", "폴더", "المجلدات"),
        "Downloaded" to listOf("Scaricati", "Téléchargés", "Descargados", "Heruntergeladen", "Baixados", "Загруженное", "Pobrane", "İndirilenler", "ダウンロード済み", "已下载", "다운로드됨", "تم التنزيل"),
        "Made for you" to listOf("Creato per te", "Conçu pour vous", "Creado para ti", "Für dich erstellt", "Feito para você", "Для вас", "Stworzone dla Ciebie", "Senin için hazırlandı", "あなたのために", "为你制作", "나를 위해 만든", "صُنعت لك"),
        "Music" to listOf("Musica", "Musique", "Música", "Musik", "Música", "Музыка", "Muzyka", "Müzik", "音楽", "音乐", "음악", "الموسيقى")
    )
    private val labelKeys = translations.keys.associateBy { it.lowercase(Locale.ROOT) }

    fun text(key: String, locale: Locale = Locale.getDefault()): String {
        val index = languages.indexOf(locale.language.lowercase(Locale.ROOT))
        return if (index < 0) key else translations[key]?.get(index) ?: key
    }

    // Only used for known filter labels, not arbitrary Spotify titles.
    fun label(value: String, locale: Locale = Locale.getDefault()): String {
        if (locale.language == "en" || locale.language !in languages) return value
        val key = labelKeys[value.lowercase(Locale.ROOT)] ?: return value
        return text(key, locale)
    }

    fun featuring(name: String?, locale: Locale = Locale.getDefault()): String =
        text("Featuring {name}", locale).replace("{name}", name.orEmpty()).trim()

    fun publicPlaylistCount(count: Any?, locale: Locale = Locale.getDefault()): String =
        text("Total Public Playlists Count : {count}", locale).replace("{count}", count.toString())

    // Use BCP 47 for localized content requests. Keep existing API locale fields unchanged.
    fun apiLocale(locale: Locale = Locale.getDefault()): String =
        locale.language.lowercase(Locale.ROOT).takeIf { it == "en" || it in languages } ?: "en"

    // Library filter names are passed back to Spotify as query values. Do not localize
    // those requests, mutations, login, or other operations with unverified contracts.
    fun graphLanguage(operation: String, locale: Locale = Locale.getDefault()): String? =
        if (operation in setOf("home", "homeSection", "getAlbum", "queryArtistOverview") && apiLocale(locale) != "en")
            acceptLanguage(locale) else null

    fun acceptLanguage(locale: Locale = Locale.getDefault()): String {
        val language = apiLocale(locale)
        if (language != locale.language.lowercase(Locale.ROOT)) return "en"
        val tag = locale.toLanguageTag()
        if (tag.equals(language, ignoreCase = true)) {
            return if (language == "en") "en" else "$language,en;q=0.8"
        }
        return if (language == "en") "$tag,en;q=0.9" else "$tag,$language;q=0.9,en;q=0.8"
    }
}
