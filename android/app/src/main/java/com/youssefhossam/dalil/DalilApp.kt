package com.youssefhossam.dalil

import android.app.Application
import java.util.Locale

/**
 * The app starts here so one rule holds everywhere: numbers are written 0-9.
 *
 * The owner asked for English numerals in the Arabic interface. Strings were easy; the numbers built at
 * run time were not, because Java formats them with the phone's locale, which turns 2027 into 2027. The
 * locale is rebuilt with the `latn` numbering system, so every formatter, clock and counter agrees.
 */
class DalilApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            val latin = Locale.Builder()
                .setLocale(Locale.getDefault())
                .setUnicodeLocaleKeyword("nu", "latn")
                .build()
            Locale.setDefault(latin)
        }
    }
}
