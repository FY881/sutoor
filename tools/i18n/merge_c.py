#!/usr/bin/env python3
"""One-off: merges track C's own strings (strings_c.xml: c_*) for the 15 translated locales into translations/<q>.json.
Values are listed in KEYS order, one per line. Re-running is safe (overwrites the c_* keys only)."""
import json, os

HERE = os.path.dirname(__file__)
KEYS = """c_app_language c_lang_auto c_lang_auto_sub c_pseudo_title c_numerals c_num_auto c_num_arabic c_num_persian c_num_latin
c_calendar c_cal_auto c_cal_gregorian c_cal_hijri c_cal_persian c_cal_both c_today_is c_arabic_reading c_diacritics c_diac_show
c_diac_light c_diac_hide c_kashida c_bidi c_poetry c_quran c_quran_sub c_verse_links c_hyphenation c_hyphenation_sub
c_text_direction c_dir_auto c_dir_rtl c_dir_ltr c_dir_vertical c_book_language c_detected c_script_fonts c_font_pack_bundled
c_font_pack_download c_dictionaries c_dict_installed c_dict_not_installed c_root_pattern c_root c_pattern c_siblings
c_vocab_bank c_vocab_due c_vocab_export c_again c_hard c_good c_easy c_translate c_religious_notice c_verse_source
c_preview_text c_show_answer c_theme_day c_theme_night c_theme_night_contrast c_theme_sepia c_theme_sepia_contrast
c_theme_twilight c_theme_console c_theme_paper c_theme_sand c_theme_mint c_theme_rose c_theme_ocean c_theme_slate c_theme_dim
c_theme_amoled""".split()

T = {}
P = {}

T["fr"] = """Langue de l'application
Automatique
Suit votre téléphone : %1$s
Pseudo-langues (développeur)
Chiffres
Comme la langue de l'application
Arabes orientaux ٠١٢٣
Persans ۰۱۲۳
Latins 0123
Calendrier
Selon la langue
Grégorien
Hégirien
Hégirien solaire (persan)
Grégorien et hégirien
Aujourd'hui : %1$s
L'arabe dans la lecture
Signes diacritiques
Afficher
Légers (chadda et signes utiles)
Masquer
Justifier avec la kachida
Direction automatique par paragraphe
Poésie classique en deux hémistiches
Affichage protégé du texte coranique
Police du mushaf, ni vocalisation ni reformulation automatiques
Références de versets cliquables
Césure selon la langue du livre
Désactivée automatiquement pour l'arabe, l'hébreu et le persan
Sens du texte
Automatique
De droite à gauche
De gauche à droite
Vertical
Langue du livre
Détectée automatiquement : %1$s
Polices par écriture
Intégrée
Téléchargée au besoin
Dictionnaires hors ligne
Installé
Non installé
Racine et schème
Racine : %1$s
Schème : %1$s
Mots de la même famille
Banque de vocabulaire
À réviser aujourd'hui
Exporter vers Anki
À revoir
Difficile
Bien
Facile
Traduire
Texte religieux : seules des citations du livre lui-même sont affichées, sans interprétation ni avis juridique de l'IA.
Texte du verset tiré de Tanzil (CC BY 3.0), à l'identique
Sutoor lit avec vous dans toutes les langues
Afficher le sens
Jour
Nuit
Nuit contrastée
Sépia
Sépia contrasté
Crépuscule
Console
Papier
Sable
Menthe
Rose
Océan
Ardoise
Tamisé
AMOLED"""
P["fr"] = {"c_books": {"one": "%1$d livre", "many": "%1$d de livres", "other": "%1$d livres"},
           "c_minutes": {"one": "%1$d minute", "many": "%1$d de minutes", "other": "%1$d minutes"},
           "c_selected": {"one": "%1$d sélectionné", "many": "%1$d de sélectionnés", "other": "%1$d sélectionnés"},
           "c_words_due": {"one": "%1$d mot à réviser", "many": "%1$d de mots à réviser", "other": "%1$d mots à réviser"}}

T["es"] = """Idioma de la aplicación
Automático
Sigue a tu teléfono: %1$s
Pseudoidiomas (desarrollador)
Dígitos
Igual que el idioma de la app
Arábigo-índicos ٠١٢٣
Persas ۰۱۲۳
Latinos 0123
Calendario
Según el idioma
Gregoriano
Hégira
Hégira solar (persa)
Gregoriano y Hégira
Hoy: %1$s
El árabe en la lectura
Diacríticos
Mostrar
Ligeros (shadda y signos aclaratorios)
Ocultar
Justificar con kashida
Dirección automática por párrafo
Poesía clásica en dos hemistiquios
Visualización protegida del texto coránico
Fuente del mushaf, sin vocalización ni reescritura automáticas
Referencias de versículos pulsables
Separación silábica según el idioma del libro
Se desactiva automáticamente para árabe, hebreo y persa
Dirección del texto
Automática
De derecha a izquierda
De izquierda a derecha
Vertical
Idioma del libro
Detectado automáticamente: %1$s
Fuentes por sistema de escritura
Incluida
Se descarga cuando hace falta
Diccionarios sin conexión
Instalado
No instalado
Raíz y patrón
Raíz: %1$s
Patrón: %1$s
Palabras de la misma familia
Banco de vocabulario
Para repasar hoy
Exportar a Anki
Otra vez
Difícil
Bien
Fácil
Traducir
Texto religioso: solo se muestran citas del propio libro, sin interpretación ni dictámenes de la IA.
Texto del versículo de Tanzil (CC BY 3.0), literal
Sutoor lee contigo en todos los idiomas
Mostrar significado
Día
Noche
Noche de alto contraste
Sepia
Sepia de alto contraste
Crepúsculo
Consola
Papel
Arena
Menta
Rosa
Océano
Pizarra
Tenue
AMOLED"""
P["es"] = {"c_books": {"one": "%1$d libro", "many": "%1$d de libros", "other": "%1$d libros"},
           "c_minutes": {"one": "%1$d minuto", "many": "%1$d de minutos", "other": "%1$d minutos"},
           "c_selected": {"one": "%1$d seleccionado", "many": "%1$d de seleccionados", "other": "%1$d seleccionados"},
           "c_words_due": {"one": "%1$d palabra por repasar", "many": "%1$d de palabras por repasar", "other": "%1$d palabras por repasar"}}

T["de"] = """App-Sprache
Automatisch
Folgt deinem Telefon: %1$s
Pseudo-Sprachen (Entwickler)
Ziffern
Wie die App-Sprache
Arabisch-indisch ٠١٢٣
Persisch ۰۱۲۳
Lateinisch 0123
Kalender
Nach Sprache
Gregorianisch
Hidschri
Sonnen-Hidschri (persisch)
Gregorianisch und Hidschri
Heute: %1$s
Arabisch beim Lesen
Vokalzeichen
Anzeigen
Leicht (Schadda und eindeutige Zeichen)
Ausblenden
Blocksatz mit Kaschida
Automatische Richtung pro Absatz
Klassische Verse in zwei Halbversen
Geschützte Anzeige von Korantext
Mushaf-Schrift, keine automatische Vokalisierung oder Umformulierung
Antippbare Versverweise
Silbentrennung nach Buchsprache
Für Arabisch, Hebräisch und Persisch automatisch aus
Textrichtung
Automatisch
Von rechts nach links
Von links nach rechts
Vertikal
Buchsprache
Automatisch erkannt: %1$s
Schriften je Schriftsystem
Integriert
Wird bei Bedarf geladen
Offline-Wörterbücher
Installiert
Nicht installiert
Wurzel und Muster
Wurzel: %1$s
Muster: %1$s
Verwandte Wörter
Vokabelbank
Heute fällig
Nach Anki exportieren
Nochmal
Schwer
Gut
Einfach
Übersetzen
Religiöser Text: Es werden nur Zitate aus dem Buch selbst gezeigt, ohne Auslegung oder Rechtsgutachten der KI.
Verstext von Tanzil (CC BY 3.0), wörtlich
Sutoor liest mit dir in jeder Sprache
Bedeutung zeigen
Tag
Nacht
Nacht kontrastreich
Sepia
Sepia kontrastreich
Dämmerung
Konsole
Papier
Sand
Minze
Rose
Ozean
Schiefer
Gedimmt
AMOLED"""
P["de"] = {"c_books": {"one": "%1$d Buch", "other": "%1$d Bücher"}, "c_minutes": {"one": "%1$d Minute", "other": "%1$d Minuten"},
           "c_selected": {"one": "%1$d ausgewählt", "other": "%1$d ausgewählt"}, "c_words_due": {"one": "%1$d Wort zu wiederholen", "other": "%1$d Wörter zu wiederholen"}}

T["pt-rBR"] = """Idioma do app
Automático
Segue o seu celular: %1$s
Pseudoidiomas (desenvolvedor)
Algarismos
Igual ao idioma do app
Arábico-índicos ٠١٢٣
Persas ۰۱۲۳
Latinos 0123
Calendário
Conforme o idioma
Gregoriano
Hégira
Hégira solar (persa)
Gregoriano e Hégira
Hoje: %1$s
O árabe na leitura
Diacríticos
Mostrar
Leves (shadda e sinais esclarecedores)
Ocultar
Justificar com kashida
Direção automática por parágrafo
Poesia clássica em dois hemistíquios
Exibição protegida do texto corânico
Fonte do mushaf, sem vocalização ou reescrita automáticas
Referências de versículos tocáveis
Hifenização pelo idioma do livro
Desativada automaticamente para árabe, hebraico e persa
Direção do texto
Automática
Da direita para a esquerda
Da esquerda para a direita
Vertical
Idioma do livro
Detectado automaticamente: %1$s
Fontes por sistema de escrita
Incluída
Baixada quando necessário
Dicionários offline
Instalado
Não instalado
Raiz e padrão
Raiz: %1$s
Padrão: %1$s
Palavras da mesma família
Banco de vocabulário
Para revisar hoje
Exportar para o Anki
De novo
Difícil
Bom
Fácil
Traduzir
Texto religioso: apenas citações do próprio livro são exibidas, sem interpretação ou pareceres da IA.
Texto do versículo do Tanzil (CC BY 3.0), literal
O Sutoor lê com você em qualquer idioma
Mostrar significado
Dia
Noite
Noite com alto contraste
Sépia
Sépia com alto contraste
Crepúsculo
Console
Papel
Areia
Hortelã
Rosa
Oceano
Ardósia
Suave
AMOLED"""
P["pt-rBR"] = {"c_books": {"one": "%1$d livro", "many": "%1$d de livros", "other": "%1$d livros"},
               "c_minutes": {"one": "%1$d minuto", "many": "%1$d de minutos", "other": "%1$d minutos"},
               "c_selected": {"one": "%1$d selecionado", "many": "%1$d de selecionados", "other": "%1$d selecionados"},
               "c_words_due": {"one": "%1$d palavra para revisar", "many": "%1$d de palavras para revisar", "other": "%1$d palavras para revisar"}}

T["tr"] = """Uygulama dili
Otomatik
Telefonunuzu izler: %1$s
Sözde diller (geliştirici)
Rakamlar
Uygulama diliyle aynı
Arap-Hint ٠١٢٣
Farsça ۰۱۲۳
Latin 0123
Takvim
Dile göre
Miladi
Hicri
Hicri şemsi (Fars)
Miladi ve Hicri
Bugün: %1$s
Okumada Arapça
Harekeler
Göster
Hafif (şedde ve ayırt edici işaretler)
Gizle
Keşide ile iki yana yasla
Paragraf başına otomatik yön
Klasik şiiri iki mısra hâlinde diz
Kuran metninin korumalı gösterimi
Mushaf yazı tipi, otomatik hareke veya yeniden yazma yok
Dokunulabilir ayet referansları
Kitap diline göre heceleme
Arapça, İbranice ve Farsça için otomatik kapalı
Metin yönü
Otomatik
Sağdan sola
Soldan sağa
Dikey
Kitap dili
Otomatik algılandı: %1$s
Yazı sistemine göre yazı tipleri
Yerleşik
Gerektiğinde indirilir
Çevrimdışı sözlükler
Yüklü
Yüklü değil
Kök ve vezin
Kök: %1$s
Vezin: %1$s
Aynı kökten kelimeler
Kelime bankası
Bugün tekrarlanacak
Anki'ye aktar
Tekrar
Zor
İyi
Kolay
Çevir
Dini metin: yalnızca kitabın kendisinden alıntılar gösterilir; yapay zekâ yorum veya fetva vermez.
Ayet metni Tanzil'den (CC BY 3.0), birebir
Sutoor her dilde sizinle okur
Anlamı göster
Gündüz
Gece
Yüksek kontrastlı gece
Sepya
Yüksek kontrastlı sepya
Alacakaranlık
Konsol
Kâğıt
Kum
Nane
Gül
Okyanus
Arduvaz
Loş
AMOLED"""
P["tr"] = {"c_books": {"one": "%1$d kitap", "other": "%1$d kitap"}, "c_minutes": {"one": "%1$d dakika", "other": "%1$d dakika"},
           "c_selected": {"one": "%1$d seçili", "other": "%1$d seçili"}, "c_words_due": {"one": "Tekrarlanacak %1$d kelime", "other": "Tekrarlanacak %1$d kelime"}}

T["ru"] = """Язык приложения
Автоматически
Как на телефоне: %1$s
Псевдоязыки (для разработчика)
Цифры
Как язык приложения
Арабско-индийские ٠١٢٣
Персидские ۰۱۲۳
Латинские 0123
Календарь
По языку
Григорианский
Хиджра
Солнечная хиджра (персидский)
Григорианский и хиджра
Сегодня: %1$s
Арабский при чтении
Огласовки
Показывать
Лёгкие (шадда и различительные знаки)
Скрывать
Выравнивание кашидой
Автонаправление для каждого абзаца
Классические стихи в два полустишия
Защищённый показ текста Корана
Шрифт мусхафа, без автоматической огласовки и перефразирования
Нажимаемые ссылки на аяты
Переносы по языку книги
Автоматически отключены для арабского, иврита и персидского
Направление текста
Автоматически
Справа налево
Слева направо
Вертикально
Язык книги
Определён автоматически: %1$s
Шрифты для каждой письменности
Встроен
Загружается по необходимости
Офлайн-словари
Установлен
Не установлен
Корень и модель
Корень: %1$s
Модель: %1$s
Однокоренные слова
Словарный банк
На сегодня
Экспорт в Anki
Снова
Трудно
Хорошо
Легко
Перевести
Религиозный текст: показываются только цитаты из самой книги, без толкований и фетв от ИИ.
Текст аята из Tanzil (CC BY 3.0), дословно
Sutoor читает с вами на любом языке
Показать значение
День
Ночь
Ночь, контраст
Сепия
Сепия, контраст
Сумерки
Консоль
Бумага
Песок
Мята
Роза
Океан
Сланец
Приглушённый
AMOLED"""
P["ru"] = {"c_books": {"one": "%1$d книга", "few": "%1$d книги", "many": "%1$d книг", "other": "%1$d книги"},
           "c_minutes": {"one": "%1$d минута", "few": "%1$d минуты", "many": "%1$d минут", "other": "%1$d минуты"},
           "c_selected": {"one": "Выбран %1$d", "few": "Выбрано %1$d", "many": "Выбрано %1$d", "other": "Выбрано %1$d"},
           "c_words_due": {"one": "%1$d слово к повторению", "few": "%1$d слова к повторению", "many": "%1$d слов к повторению", "other": "%1$d слова к повторению"}}

T["in"] = """Bahasa aplikasi
Otomatis
Mengikuti ponsel Anda: %1$s
Pseudo-bahasa (pengembang)
Angka
Sama dengan bahasa aplikasi
Arab-India ٠١٢٣
Persia ۰۱۲۳
Latin 0123
Kalender
Sesuai bahasa
Masehi
Hijriah
Hijriah Syamsiah (Persia)
Masehi dan Hijriah
Hari ini: %1$s
Bahasa Arab saat membaca
Harakat
Tampilkan
Ringan (syaddah dan tanda pembeda)
Sembunyikan
Rata kanan-kiri dengan kasyidah
Arah otomatis per paragraf
Syair klasik dalam dua larik
Tampilan terlindungi untuk teks Al-Qur'an
Huruf mushaf, tanpa harakat atau parafrase otomatis
Rujukan ayat yang dapat diketuk
Pemenggalan kata sesuai bahasa buku
Otomatis mati untuk bahasa Arab, Ibrani, dan Persia
Arah teks
Otomatis
Kanan ke kiri
Kiri ke kanan
Vertikal
Bahasa buku
Terdeteksi otomatis: %1$s
Huruf untuk setiap aksara
Bawaan
Diunduh saat diperlukan
Kamus luring
Terpasang
Belum terpasang
Akar kata dan pola
Akar: %1$s
Pola: %1$s
Kata seakar
Bank kosakata
Untuk diulang hari ini
Ekspor ke Anki
Ulangi
Sulit
Baik
Mudah
Terjemahkan
Teks keagamaan: hanya kutipan dari buku itu sendiri yang ditampilkan, tanpa tafsir atau fatwa dari AI.
Teks ayat dari Tanzil (CC BY 3.0), apa adanya
Sutoor membaca bersama Anda dalam semua bahasa
Tampilkan arti
Siang
Malam
Malam kontras tinggi
Sepia
Sepia kontras tinggi
Senja
Konsol
Kertas
Pasir
Mint
Mawar
Samudra
Batu tulis
Redup
AMOLED"""
P["in"] = {"c_books": {"other": "%1$d buku"}, "c_minutes": {"other": "%1$d menit"}, "c_selected": {"other": "%1$d dipilih"}, "c_words_due": {"other": "%1$d kata untuk diulang"}}

T["ms"] = """Bahasa aplikasi
Automatik
Mengikut telefon anda: %1$s
Pseudo-bahasa (pembangun)
Angka
Sama seperti bahasa aplikasi
Arab-India ٠١٢٣
Parsi ۰۱۲۳
Latin 0123
Kalendar
Mengikut bahasa
Masihi
Hijrah
Hijrah Syamsiah (Parsi)
Masihi dan Hijrah
Hari ini: %1$s
Bahasa Arab semasa membaca
Baris
Tunjukkan
Ringan (syaddah dan tanda pembeza)
Sembunyikan
Jajar dengan kasyidah
Arah automatik bagi setiap perenggan
Syair klasik dalam dua rangkap
Paparan dilindungi untuk teks al-Quran
Fon mushaf, tanpa baris atau olahan semula automatik
Rujukan ayat yang boleh diketik
Pemenggalan kata mengikut bahasa buku
Dimatikan secara automatik untuk bahasa Arab, Ibrani dan Parsi
Arah teks
Automatik
Kanan ke kiri
Kiri ke kanan
Menegak
Bahasa buku
Dikesan secara automatik: %1$s
Fon bagi setiap tulisan
Terbina dalam
Dimuat turun apabila perlu
Kamus luar talian
Dipasang
Belum dipasang
Akar kata dan wazan
Akar: %1$s
Wazan: %1$s
Kata seakar
Bank kosa kata
Untuk diulang kaji hari ini
Eksport ke Anki
Semula
Sukar
Baik
Mudah
Terjemah
Teks agama: hanya petikan daripada buku itu sendiri dipaparkan, tanpa tafsiran atau fatwa daripada AI.
Teks ayat daripada Tanzil (CC BY 3.0), sebagaimana asal
Sutoor membaca bersama anda dalam setiap bahasa
Tunjukkan maksud
Siang
Malam
Malam kontras tinggi
Sepia
Sepia kontras tinggi
Senja
Konsol
Kertas
Pasir
Pudina
Mawar
Lautan
Batu loh
Malap
AMOLED"""
P["ms"] = {"c_books": {"other": "%1$d buku"}, "c_minutes": {"other": "%1$d minit"}, "c_selected": {"other": "%1$d dipilih"}, "c_words_due": {"other": "%1$d perkataan untuk diulang kaji"}}

T["hi"] = """ऐप की भाषा
स्वचालित
आपके फ़ोन के अनुसार: %1$s
छद्म-भाषाएँ (डेवलपर)
अंक
ऐप की भाषा के अनुसार
अरबी-भारतीय ٠١٢٣
फ़ारसी ۰۱۲۳
लैटिन 0123
कैलेंडर
भाषा के अनुसार
ग्रेगोरियन
हिजरी
सौर हिजरी (फ़ारसी)
ग्रेगोरियन और हिजरी
आज: %1$s
पढ़ते समय अरबी
स्वर-चिह्न (तश्कील)
दिखाएँ
हल्के (शद्दा और अर्थ-भेदक चिह्न)
छिपाएँ
कशीदा से दोनों ओर संरेखण
हर अनुच्छेद की स्वचालित दिशा
शास्त्रीय कविता दो अर्धपंक्तियों में
क़ुरआन पाठ का सुरक्षित प्रदर्शन
मुसहफ़ फ़ॉन्ट, कोई स्वचालित स्वर-चिह्न या पुनर्लेखन नहीं
टैप करने योग्य आयत संदर्भ
किताब की भाषा के अनुसार शब्द-विभाजन
अरबी, हिब्रू और फ़ारसी के लिए स्वतः बंद
पाठ की दिशा
स्वचालित
दाएँ से बाएँ
बाएँ से दाएँ
ऊर्ध्वाधर
किताब की भाषा
स्वतः पहचानी गई: %1$s
हर लिपि के फ़ॉन्ट
अंतर्निहित
ज़रूरत पड़ने पर डाउनलोड
ऑफ़लाइन शब्दकोश
इंस्टॉल है
इंस्टॉल नहीं
मूल और वज़न
मूल: %1$s
वज़न: %1$s
एक ही मूल के शब्द
शब्द भंडार
आज दोहराने के लिए
Anki में निर्यात करें
फिर से
कठिन
अच्छा
आसान
अनुवाद करें
धार्मिक पाठ: केवल किताब के अपने उद्धरण दिखाए जाते हैं, AI की ओर से कोई व्याख्या या फ़तवा नहीं।
आयत का पाठ Tanzil से (CC BY 3.0), अक्षरशः
सुतूर हर भाषा में आपके साथ पढ़ता है
अर्थ दिखाएँ
दिन
रात
उच्च कंट्रास्ट रात
सेपिया
उच्च कंट्रास्ट सेपिया
संध्या
कंसोल
काग़ज़
रेत
पुदीना
गुलाब
सागर
स्लेट
मंद
AMOLED"""
P["hi"] = {"c_books": {"one": "%1$d किताब", "other": "%1$d किताबें"}, "c_minutes": {"one": "%1$d मिनट", "other": "%1$d मिनट"},
           "c_selected": {"one": "%1$d चुना गया", "other": "%1$d चुने गए"}, "c_words_due": {"one": "दोहराने के लिए %1$d शब्द", "other": "दोहराने के लिए %1$d शब्द"}}

T["zh-rCN"] = """应用语言
自动
跟随手机：%1$s
伪语言（开发者）
数字
与应用语言一致
阿拉伯-印度数字 ٠١٢٣
波斯数字 ۰۱۲۳
拉丁数字 0123
日历
按语言
公历
伊斯兰历
波斯太阳历
公历与伊斯兰历
今天：%1$s
阅读中的阿拉伯语
元音符号
显示
简化（叠音符与辨义符号）
隐藏
用延伸线（kashida）两端对齐
每段自动文字方向
古典诗歌分两半句排版
古兰经文受保护显示
经书字体，不自动加符号、不改写
可点击的经文出处
按书籍语言断字
阿拉伯语、希伯来语、波斯语自动关闭
文字方向
自动
从右到左
从左到右
竖排
书籍语言
自动识别：%1$s
各文字的字体
内置
需要时下载
离线词典
已安装
未安装
词根与词型
词根：%1$s
词型：%1$s
同根词
生词本
今日待复习
导出到 Anki
重来
困难
良好
简单
翻译
宗教文本：仅显示书中原文引文，AI 不作解读或裁决。
经文取自 Tanzil（CC BY 3.0），逐字原文
Sutoor 陪你用任何语言阅读
显示释义
白天
夜间
夜间高对比度
棕褐
棕褐高对比度
暮色
终端
纸张
沙色
薄荷
玫瑰
海洋
石板
暗淡
AMOLED"""
P["zh-rCN"] = {"c_books": {"other": "%1$d 本书"}, "c_minutes": {"other": "%1$d 分钟"}, "c_selected": {"other": "已选 %1$d 项"}, "c_words_due": {"other": "%1$d 个词待复习"}}

T["ja"] = """アプリの言語
自動
スマートフォンに合わせる：%1$s
疑似言語（開発者向け）
数字
アプリの言語に合わせる
アラビア・インド数字 ٠١٢٣
ペルシア数字 ۰۱۲۳
ラテン数字 0123
暦
言語に合わせる
西暦
ヒジュラ暦
太陽ヒジュラ暦（ペルシア）
西暦とヒジュラ暦
今日：%1$s
読書中のアラビア語
母音記号
表示
簡易（シャッダと区別に必要な記号）
非表示
カシーダで両端揃え
段落ごとに自動で方向を判定
古典詩を二つの半句に配置
クルアーン本文の保護表示
ムスハフ書体、自動の母音付けや言い換えなし
タップできる節の出典
本の言語に合わせてハイフネーション
アラビア語・ヘブライ語・ペルシア語では自動でオフ
文字の方向
自動
右から左
左から右
縦書き
本の言語
自動検出：%1$s
文字体系ごとのフォント
内蔵
必要なときにダウンロード
オフライン辞書
インストール済み
未インストール
語根と語型
語根：%1$s
語型：%1$s
同じ語根の単語
単語帳
今日の復習
Anki に書き出す
もう一度
難しい
普通
簡単
翻訳
宗教的なテキスト：本からの引用のみを表示し、AI による解釈や見解は示しません。
節の本文は Tanzil（CC BY 3.0）からそのまま引用
Sutoor はどの言語でもあなたと一緒に読みます
意味を表示
昼
夜
夜（高コントラスト）
セピア
セピア（高コントラスト）
薄暮
コンソール
紙
砂
ミント
ローズ
オーシャン
スレート
薄暗い
AMOLED"""
P["ja"] = {"c_books": {"other": "%1$d 冊"}, "c_minutes": {"other": "%1$d 分"}, "c_selected": {"other": "%1$d 件選択"}, "c_words_due": {"other": "復習する単語 %1$d 件"}}

T["fa"] = """زبان برنامه
خودکار
مطابق گوشی شما: %1$s
زبان‌های آزمایشی (توسعه‌دهنده)
ارقام
مطابق زبان برنامه
عربی-هندی ٠١٢٣
فارسی ۰۱۲۳
لاتین 0123
تقویم
مطابق زبان
میلادی
هجری قمری
هجری شمسی
میلادی و هجری
امروز: %1$s
عربی در خواندن
اِعراب
نمایش
سبک (تشدید و نشانه‌های رفع ابهام)
پنهان
تراز با کشیده
جهت خودکار برای هر بند
چیدمان شعر کلاسیک در دو مصراع
نمایش محافظت‌شدهٔ متن قرآن
قلم مصحف، بدون اعراب‌گذاری یا بازنویسی خودکار
ارجاع‌های آیه قابل لمس
شکستن واژه بر اساس زبان کتاب
برای عربی، عبری و فارسی خودکار خاموش است
جهت متن
خودکار
راست به چپ
چپ به راست
عمودی
زبان کتاب
تشخیص خودکار: %1$s
قلم‌ها برای هر خط
داخلی
هنگام نیاز بارگیری می‌شود
واژه‌نامه‌های آفلاین
نصب‌شده
نصب‌نشده
ریشه و وزن
ریشه: %1$s
وزن: %1$s
واژه‌های هم‌ریشه
بانک واژگان
مرور امروز
برون‌بری به Anki
دوباره
سخت
خوب
آسان
ترجمه
متن دینی: فقط نقل‌قول‌هایی از خود کتاب نمایش داده می‌شود، بدون تفسیر یا فتوا از هوش مصنوعی.
متن آیه از Tanzil (CC BY 3.0)، بدون تغییر
سطور در هر زبانی همراه شما می‌خواند
نمایش معنی
روز
شب
شب با کنتراست بالا
سپیا
سپیا با کنتراست بالا
گرگ‌ومیش
کنسول
کاغذ
شن
نعنا
گل‌سرخ
اقیانوس
تخته‌سنگ
کم‌نور
AMOLED"""
P["fa"] = {"c_books": {"one": "%1$d کتاب", "other": "%1$d کتاب"}, "c_minutes": {"one": "%1$d دقیقه", "other": "%1$d دقیقه"},
           "c_selected": {"one": "%1$d انتخاب‌شده", "other": "%1$d انتخاب‌شده"}, "c_words_due": {"one": "%1$d واژه برای مرور", "other": "%1$d واژه برای مرور"}}

T["ur"] = """ایپ کی زبان
خودکار
آپ کے فون کے مطابق: %1$s
فرضی زبانیں (ڈویلپر)
ہندسے
ایپ کی زبان کے مطابق
عربی-ہندی ٠١٢٣
فارسی ۰۱۲۳
لاطینی 0123
کیلنڈر
زبان کے مطابق
عیسوی
ہجری
ہجری شمسی (فارسی)
عیسوی اور ہجری
آج: %1$s
مطالعے میں عربی
اعراب
دکھائیں
ہلکے (تشدید اور ابہام دور کرنے والی علامات)
چھپائیں
کشیدہ کے ساتھ دونوں طرف برابر
ہر پیراگراف کی خودکار سمت
کلاسیکی شاعری دو مصرعوں میں
قرآنی متن کی محفوظ نمائش
مصحف فونٹ، خودکار اعراب یا تبدیلی کے بغیر
آیات کے حوالے قابلِ لمس
کتاب کی زبان کے مطابق لفظ توڑنا
عربی، عبرانی اور فارسی کے لیے خود بخود بند
متن کی سمت
خودکار
دائیں سے بائیں
بائیں سے دائیں
عمودی
کتاب کی زبان
خودکار شناخت: %1$s
ہر رسم الخط کے فونٹس
شامل
ضرورت پر ڈاؤن لوڈ
آف لائن لغات
نصب شدہ
نصب نہیں
مادہ اور وزن
مادہ: %1$s
وزن: %1$s
ہم مادہ الفاظ
الفاظ کا بینک
آج دہرانے کے لیے
Anki میں برآمد کریں
دوبارہ
مشکل
اچھا
آسان
ترجمہ
مذہبی متن: صرف کتاب کے اپنے اقتباسات دکھائے جاتے ہیں، مصنوعی ذہانت کی طرف سے کوئی تفسیر یا فتویٰ نہیں۔
آیت کا متن Tanzil سے (CC BY 3.0)، حرف بہ حرف
سطور ہر زبان میں آپ کے ساتھ پڑھتا ہے
معنی دکھائیں
دن
رات
اعلیٰ تضاد رات
سیپیا
اعلیٰ تضاد سیپیا
شفق
کنسول
کاغذ
ریت
پودینہ
گلاب
سمندر
سلیٹ
مدھم
AMOLED"""
P["ur"] = {"c_books": {"one": "%1$d کتاب", "other": "%1$d کتابیں"}, "c_minutes": {"one": "%1$d منٹ", "other": "%1$d منٹ"},
           "c_selected": {"one": "%1$d منتخب", "other": "%1$d منتخب"}, "c_words_due": {"one": "دہرانے کے لیے %1$d لفظ", "other": "دہرانے کے لیے %1$d الفاظ"}}

T["iw"] = """שפת האפליקציה
אוטומטי
לפי הטלפון: %1$s
שפות מדומות (למפתחים)
ספרות
כמו שפת האפליקציה
ערביות-הודיות ٠١٢٣
פרסיות ۰۱۲۳
לטיניות 0123
לוח שנה
לפי השפה
גרגוריאני
היג׳רי
היג׳רי סולארי (פרסי)
גרגוריאני והיג׳רי
היום: %1$s
ערבית בקריאה
סימני ניקוד
הצגה
קל (שדה וסימנים מבחינים)
הסתרה
יישור בעזרת כשידה
כיוון אוטומטי לכל פסקה
שירה קלאסית בשני חצאי בית
תצוגה מוגנת של טקסט הקוראן
גופן מצחף, ללא ניקוד או ניסוח מחדש אוטומטיים
הפניות לפסוקים שאפשר להקיש עליהן
מקפים לפי שפת הספר
כבוי אוטומטית לערבית, עברית ופרסית
כיוון הטקסט
אוטומטי
מימין לשמאל
משמאל לימין
אנכי
שפת הספר
זוהתה אוטומטית: %1$s
גופנים לכל כתב
מובנה
יורד בעת הצורך
מילונים לא מקוונים
מותקן
לא מותקן
שורש ומשקל
שורש: %1$s
משקל: %1$s
מילים מאותו שורש
בנק מילים
לחזרה היום
ייצוא ל-Anki
שוב
קשה
טוב
קל
תרגום
טקסט דתי: מוצגים רק ציטוטים מהספר עצמו, ללא פרשנות או פסיקה מהבינה המלאכותית.
נוסח הפסוק מ-Tanzil ‏(CC BY 3.0), מילה במילה
Sutoor קורא איתך בכל שפה
הצגת הפירוש
יום
לילה
לילה בניגודיות גבוהה
ספיה
ספיה בניגודיות גבוהה
דמדומים
מסוף
נייר
חול
נענע
ורד
אוקיינוס
צפחה
מעומעם
AMOLED"""
P["iw"] = {"c_books": {"one": "ספר אחד", "two": "שני ספרים", "other": "%1$d ספרים"}, "c_minutes": {"one": "דקה אחת", "two": "שתי דקות", "other": "%1$d דקות"},
           "c_selected": {"one": "פריט אחד נבחר", "two": "שני פריטים נבחרו", "other": "%1$d נבחרו"}, "c_words_due": {"one": "מילה אחת לחזרה", "two": "שתי מילים לחזרה", "other": "%1$d מילים לחזרה"}}

T["b+ckb"] = """زمانی ئەپ
خۆکار
بەپێی مۆبایلەکەت: %1$s
زمانە تاقیکارییەکان (گەشەپێدەر)
ژمارەکان
وەک زمانی ئەپ
عەرەبی-هیندی ٠١٢٣
فارسی ۰۱۲۳
لاتینی 0123
ڕۆژژمێر
بەپێی زمان
زایینی
کۆچی
کۆچیی هەتاوی (فارسی)
زایینی و کۆچی
ئەمڕۆ: %1$s
عەرەبی لە خوێندنەوەدا
بزوێنەکان (تەشکیل)
پیشاندان
سووک (شەدە و نیشانەی جیاکەرەوە)
شاردنەوە
ڕێکخستن بە کشیدە
ئاراستەی خۆکار بۆ هەر بڕگەیەک
شیعری کلاسیک لە دوو نیوەدێڕدا
پیشاندانی پارێزراوی دەقی قورئان
فۆنتی موسحەف، بێ تەشکیل یان دەستکاریی خۆکار
ئاماژەی ئایەتەکان دەستلێدراو
بڕینی وشە بەپێی زمانی کتێب
بۆ عەرەبی، عیبری و فارسی بە خۆکاری ناچالاکە
ئاراستەی دەق
خۆکار
ڕاست بۆ چەپ
چەپ بۆ ڕاست
ستوونی
زمانی کتێب
بە خۆکاری ناسرایەوە: %1$s
فۆنت بۆ هەر نووسینێک
ناوخۆیی
لە کاتی پێویستدا دادەگیرێت
فەرهەنگە ئۆفلاینەکان
دامەزراوە
دانەمەزراوە
ڕەگ و کێش
ڕەگ: %1$s
کێش: %1$s
وشە هاوڕەگەکان
بانکی وشە
بۆ دووبارەکردنەوەی ئەمڕۆ
هەناردەکردن بۆ Anki
دووبارە
قورس
باش
ئاسان
وەرگێڕان
دەقی ئایینی: تەنها وتەکانی خودی کتێبەکە پیشان دەدرێن، بێ لێکدانەوە یان فەتوا لە ژیریی دەستکردەوە.
دەقی ئایەت لە Tanzil (CC BY 3.0)، وەک خۆی
سطور بە هەموو زمانێک لەگەڵت دەخوێنێتەوە
پیشاندانی واتا
ڕۆژ
شەو
شەوی دژبەری بەرز
سێپیا
سێپیای دژبەری بەرز
ئێوارە
کۆنسۆڵ
کاغەز
لم
پونگ
گوڵ
ئۆقیانووس
بەردی تەخت
کاڵ
AMOLED"""
P["b+ckb"] = {"c_books": {"one": "%1$d کتێب", "other": "%1$d کتێب"}, "c_minutes": {"one": "%1$d خولەک", "other": "%1$d خولەک"},
              "c_selected": {"one": "%1$d دیاریکراو", "other": "%1$d دیاریکراو"}, "c_words_due": {"one": "%1$d وشە بۆ دووبارەکردنەوە", "other": "%1$d وشە بۆ دووبارەکردنەوە"}}

if __name__ == "__main__":
    for q, block in T.items():
        vals = block.split("\n")
        assert len(vals) == len(KEYS), (q, len(vals), len(KEYS))
        p = os.path.join(HERE, "translations", q + ".json")
        d = json.load(open(p, encoding="utf-8"))
        d.update(dict(zip(KEYS, vals)))
        d.update(P[q])
        json.dump(dict(sorted(d.items())), open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
        print(q, "ok")
