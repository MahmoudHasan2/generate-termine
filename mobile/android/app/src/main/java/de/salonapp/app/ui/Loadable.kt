package de.salonapp.app.ui

/** Lade-Zustand eines Bildschirms: lädt / Fehler (mit Wiederholen) / Daten */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val error: Throwable) : Loadable<Nothing>
    data class Ready<T>(val data: T) : Loadable<T>
}
