package dev.brahmkshatriya.echo.extension

import java.util.Locale

/** Extension-owned settings and a conservative allowlist of complete section labels. */
internal object HomeCustomizationLabels {
    private val languages = listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")
    private val labels = mapOf(
        "General" to listOf("Generale", "Général", "General", "Allgemein", "Geral", "Общие", "Ogólne", "Genel", "一般", "常规", "일반", "عام"),
        "Home customization" to listOf("Personalizzazione Home", "Personnalisation de l’accueil", "Personalización de Inicio", "Startseite anpassen", "Personalização da página inicial", "Настройка главной", "Personalizacja strony głównej", "Ana sayfayı özelleştir", "ホームのカスタマイズ", "首页自定义", "홈 맞춤설정", "تخصيص الصفحة الرئيسية"),
        "Developer" to listOf("Sviluppatore", "Développeur", "Desarrollador", "Entwickler", "Programador", "Разработчик", "Deweloper", "Geliştirici", "開発者", "开发者", "개발자", "المطور"),
        "Show New Music Friday" to listOf("Mostra New Music Friday", "Afficher New Music Friday", "Mostrar New Music Friday", "New Music Friday anzeigen", "Mostrar New Music Friday", "Показывать New Music Friday", "Pokaż New Music Friday", "New Music Friday göster", "New Music Friday を表示", "显示 New Music Friday", "New Music Friday 표시", "عرض New Music Friday"),
        "Show regional and global new releases in Music" to listOf("Mostra le nuove uscite regionali e globali nella scheda Musica", "Afficher les nouveautés régionales et mondiales dans Musique", "Mostrar novedades regionales y globales en Música", "Regionale und globale Neuerscheinungen unter Musik anzeigen", "Mostrar novidades regionais e globais em Música", "Показывать региональные и мировые новинки в разделе Музыка", "Pokaż regionalne i globalne premiery w zakładce Muzyka", "Müzik sekmesinde bölgesel ve küresel yeni çıkanları göster", "音楽タブに地域別と世界の新譜を表示", "在音乐标签页显示地区和全球新歌", "음악 탭에 지역 및 글로벌 신곡 표시", "عرض الإصدارات الإقليمية والعالمية الجديدة في الموسيقى"),
        "Show Release Radar" to listOf("Mostra Release Radar", "Afficher Release Radar", "Mostrar Release Radar", "Release Radar anzeigen", "Mostrar Release Radar", "Показывать Release Radar", "Pokaż Release Radar", "Release Radar göster", "Release Radar を表示", "显示 Release Radar", "Release Radar 표시", "عرض Release Radar"),
        "Show your personal new releases in Music" to listOf("Mostra le tue nuove uscite personalizzate nella scheda Musica", "Afficher vos nouveautés personnalisées dans Musique", "Mostrar tus novedades personalizadas en Música", "Persönliche Neuerscheinungen unter Musik anzeigen", "Mostrar as suas novidades personalizadas em Música", "Показывать персональные новинки в разделе Музыка", "Pokaż spersonalizowane premiery w zakładce Muzyka", "Müzik sekmesinde kişisel yeni çıkanlarını göster", "音楽タブにパーソナライズされた新譜を表示", "在音乐标签页显示个性化新歌", "음악 탭에 개인 맞춤 신곡 표시", "عرض إصداراتك الجديدة المخصصة في الموسيقى"),
        "Show recently played" to listOf("Mostra ascoltati di recente", "Afficher les écoutes récentes", "Mostrar escuchado recientemente", "Zuletzt gehört anzeigen", "Mostrar reproduzidos recentemente", "Показывать недавно прослушанное", "Pokaż ostatnio słuchane", "Son dinlenenleri göster", "最近再生した項目を表示", "显示最近播放", "최근 재생 항목 표시", "عرض ما تم تشغيله مؤخرًا"),
        "Keep recognized recently played sections in Home" to listOf("Mantieni visibili le sezioni riconosciute degli ascolti recenti nella Home", "Conserver les sections d’écoutes récentes reconnues dans l’accueil", "Mantener las secciones reconocidas de escuchas recientes en Inicio", "Erkannte Bereiche für zuletzt gehörte Inhalte auf der Startseite behalten", "Manter as secções reconhecidas de reproduções recentes na página inicial", "Оставлять распознанные разделы недавних прослушиваний на главной", "Zachowaj rozpoznane sekcje ostatnio słuchanych na stronie głównej", "Ana sayfada tanınan son dinlenen bölümlerini göster", "ホームの認識済み最近再生セクションを表示", "保留首页中已识别的最近播放区块", "홈에서 인식된 최근 재생 섹션 유지", "إبقاء أقسام الاستماع الأخيرة المعروفة في الصفحة الرئيسية"),
        "Hide recommendations from Home" to listOf("Nascondi consigliati dalla Home", "Masquer les recommandations de l’accueil", "Ocultar recomendaciones de Inicio", "Empfehlungen auf der Startseite ausblenden", "Ocultar recomendações da página inicial", "Скрывать рекомендации на главной", "Ukryj rekomendacje na stronie głównej", "Ana sayfada önerileri gizle", "ホームのおすすめを非表示", "在首页隐藏推荐", "홈에서 추천 숨기기", "إخفاء التوصيات من الصفحة الرئيسية"),
        "Hide recognized recommendation sections in Home" to listOf("Nasconde le sezioni di suggerimenti riconosciute nella Home", "Masquer les sections de recommandations reconnues dans l’accueil", "Ocultar secciones reconocidas de recomendaciones en Inicio", "Erkannte Empfehlungsbereiche auf der Startseite ausblenden", "Ocultar secções reconhecidas de recomendações na página inicial", "Скрывать распознанные разделы рекомендаций на главной", "Ukryj rozpoznane sekcje rekomendacji na stronie głównej", "Ana sayfada tanınan öneri bölümlerini gizle", "ホームの認識済みおすすめセクションを非表示", "隐藏首页中已识别的推荐区块", "홈에서 인식된 추천 섹션 숨기기", "إخفاء أقسام التوصيات المعروفة في الصفحة الرئيسية"),
        "Recently played" to listOf("Ascoltati di recente", "Écoutés récemment", "Escuchado recientemente", "Zuletzt gehört", "Reproduzidos recentemente", "Недавно прослушанное", "Ostatnio słuchane", "Son dinlenenler", "最近再生した項目", "最近播放", "최근 재생한 항목", "تم تشغيله مؤخرًا"),
        "Recommended for you" to listOf("Consigliati per te", "Recommandé pour vous", "Recomendado para ti", "Für dich empfohlen", "Recomendado para si", "Рекомендации для вас", "Polecane dla Ciebie", "Sana özel öneriler", "あなたへのおすすめ", "为你推荐", "회원님을 위한 추천", "موصى به لك")
    )

    fun text(key: String, locale: Locale = Locale.getDefault()): String {
        val index = languages.indexOf(locale.language.lowercase(Locale.ROOT))
        return if (index < 0) key else labels[key]?.get(index) ?: key
    }

    private fun normalize(text: String) = text.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    private fun exact(key: String, alternatives: List<String>) =
        (listOf(key) + labels[key].orEmpty() + alternatives).map(::normalize).toSet()
    private val recent = exact("Recently played", listOf("Recently listened to", "Riprodotti di recente", "Écouté récemment", "Escuchados recientemente", "Recently Played", "最近再生した曲", "最近播放的内容", "最近播放的內容"))
    private val recommended = exact("Recommended for you", listOf("Recommendations for you", "Consigliato per te", "Recommandations pour vous", "Recomendaciones para ti", "Empfehlungen für dich", "Recomendações para você", "为你推薦", "為你推薦"))
    fun isRecent(title: String?) = title != null && normalize(title) in recent
    fun isRecommended(title: String?) = title != null && normalize(title) in recommended
}
