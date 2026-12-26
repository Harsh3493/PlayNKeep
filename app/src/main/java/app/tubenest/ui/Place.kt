package app.tubenest.ui

import java.io.Serializable

/**
 * Where the user is. The tabs are all first pages: back closes the app from any of them.
 * Only a page opened from another page goes back to it. [from] is set when that page was on another tab.
 */
data class Place(val screen: Screen = Screen.HOME, val guide: Boolean = false, val from: Screen? = null) : Serializable {
    /** On wide windows the guide sits beside the settings instead of on its own page. */
    fun page(twoPane: Boolean) = if (guide && !twoPane) GUIDE else screen.ordinal

    /** Null when back should leave the app. */
    fun back(twoPane: Boolean): Place? = when {
        from != null -> Place(from)
        guide && !twoPane -> Place(screen)
        else -> null
    }

    companion object { val GUIDE = Screen.entries.size }
}
