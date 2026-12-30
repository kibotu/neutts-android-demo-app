package com.example.neuttsdemo

/**
 * Per-language default texts. The TTS line exercises that language's front end
 * (date, numbers, punctuation); the clone script is a 5–8 s read-aloud with
 * varied sounds, so a first-time cloner always has something sensible to say.
 */
object Samples {

    private val ttsTexts = mapOf(
        "en" to "Hello! Today is Tuesday, the 30th of December 2026, and it is 42 degrees " +
            "outside. Shall we meet at 6 pm in the park?",
        "de" to "Hallo! Heute ist Dienstag, der 30. Dezember 2026, und es sind 42 Grad warm. " +
            "Treffen wir uns um 18 Uhr im Park?",
        "es" to "¡Hola! Hoy es martes, 30 de diciembre de 2026, y hace 42 grados. " +
            "¿Nos vemos a las 18 h en el parque?",
        "fr" to "Bonjour ! Aujourd'hui c'est mardi, le 30 décembre 2026, et il fait 42 degrés. " +
            "On se retrouve à 18 h dans le parc ?",
        "it" to "Ciao! Oggi è martedì, 30 dicembre 2026, e ci sono 42 gradi. " +
            "Ci vediamo alle 18 al parco?",
        "ja" to "こんにちは！今日は2026年12月30日火曜日です。外は42度で、" +
            "午後6時に公園で会いましょうか？",
        "ko" to "안녕하세요! 오늘은 2026년 12월 30일 화요일입니다. 기온은 42도이고, " +
            "오후 6시에 공원에서 만날까요?",
        "pt" to "Olá! Hoje é terça-feira, 30 de dezembro de 2026, e estão 42 graus. " +
            "Nos vemos às 18 h no parque?",
        "zh" to "你好！今天是2026年12月30日星期二。外面42度，我们下午6点在公园见面好吗？",
    )

    private val cloneTexts = mapOf(
        "en" to "Hi! I'm recording a short sample of my voice, so this phone can learn how I " +
            "sound, with no internet at all. The quick brown fox jumps over the lazy dog.",
        "de" to "Hallo! Ich nehme eine kurze Sprachprobe auf, damit dieses Telefon lernen kann, " +
            "wie ich spreche — ganz ohne Internet. Der schnelle braune Fuchs springt über den faulen Hund.",
        "es" to "¡Hola! Estoy grabando una muestra corta de mi voz, para que este teléfono " +
            "aprenda cómo sueno, sin internet. El rápido zorro marrón salta sobre el perro perezoso.",
        "fr" to "Bonjour ! J'enregistre un court échantillon de ma voix, pour que ce téléphone " +
            "apprenne comment je parle, sans internet. Le rapide renard brun saute par-dessus le chien paresseux.",
        "it" to "Ciao! Sto registrando un breve campione della mia voce, così questo telefono " +
            "può imparare come suono, senza internet. La veloce volpe marrone salta sopra il cane pigro.",
        "ja" to "こんにちは。この電話が私の声を覚えられるように、短い音声サンプルを録音しています。" +
            "インターネットは使いません。",
        "ko" to "안녕하세요. 이 전화기가 제 목소리를 익힐 수 있도록 짧은 음성 샘플을 녹음합니다. " +
            "인터넷 연결은 필요 없습니다.",
        "pt" to "Olá! Estou gravando uma amostra curta da minha voz, para que este telefone " +
            "aprenda como eu falo, sem internet. A rápida raposa marrom pula sobre o cachorro preguiçoso.",
        "zh" to "你好！我正在录制一段简短的语音样本，让这台电话学习我的声音，不需要互联网。",
    )

    fun tts(code: String): String = ttsTexts[code] ?: ttsTexts.getValue("en")
    fun clone(code: String): String = cloneTexts[code] ?: cloneTexts.getValue("en")
}