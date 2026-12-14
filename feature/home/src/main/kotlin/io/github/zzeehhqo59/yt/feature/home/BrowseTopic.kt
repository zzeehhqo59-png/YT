package io.github.zzeehhqo59.yt.feature.home

/** Explicit, non-personalized seed searches; not YouTube's home recommendations. */
enum class BrowseTopic(val thaiQuery: String, val englishQuery: String) {
    HOME("", ""),
    DISCOVER("วิดีโอสารคดี ท่องเที่ยว เทคโนโลยี", "documentary travel technology"),
    MUSIC("เพลงฮิต เพลงใหม่", "new music live performances"),
    TECH("เทคโนโลยี รีวิว", "technology reviews"),
    FOOD("ทำอาหาร สูตรอาหาร", "cooking recipes"),
    TRAVEL("เที่ยวไทย ท่องเที่ยว", "travel destinations"),
    GAMING("เกม รีวิวเกม", "gaming gameplay");

    fun query(thai: Boolean) = if (thai) thaiQuery else englishQuery
}
