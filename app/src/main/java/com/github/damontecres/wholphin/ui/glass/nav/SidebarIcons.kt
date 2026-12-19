package com.github.damontecres.wholphin.ui.glass.nav

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import org.jellyfin.sdk.model.api.CollectionType

/**
 * The sidebar's symbols for pages and libraries, all vectors on the same 24-unit grid as Search,
 * Home and Settings, so the icon column lines up (Material path data, Apache 2.0).
 */
internal object SidebarIcons {
    private fun icon(
        name: String,
        path: String,
    ): ImageVector =
        ImageVector
            .Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
            .build()

    /** Favourites. */
    val Heart: ImageVector by lazy {
        icon(
            "Heart",
            "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z",
        )
    }

    /** Collections, and libraries of mixed or unknown content. */
    val Folder: ImageVector by lazy {
        icon("Folder", "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    }

    /** Playlists. */
    val BulletList: ImageVector by lazy {
        icon(
            "BulletList",
            "M4 10.5c-.83 0-1.5.67-1.5 1.5s.67 1.5 1.5 1.5 1.5-.67 1.5-1.5-.67-1.5-1.5-1.5zm0-6c-.83 0-1.5.67-1.5 1.5S3.17 7.5 4 7.5 5.5 6.83 5.5 6 4.83 4.5 4 4.5zm0 12c-.83 0-1.5.68-1.5 1.5s.68 1.5 1.5 1.5 1.5-.68 1.5-1.5-.67-1.5-1.5-1.5zM7 19h14v-2H7v2zm0-6h14v-2H7v2zm0-8v2h14V5H7z",
        )
    }

    /** Music. */
    val Music: ImageVector by lazy {
        icon("Music", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    }

    /** Home videos and music videos. */
    val Video: ImageVector by lazy {
        icon("Video", "M17 10.5V7c0-.55-.45-1-1-1H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.55 0 1-.45 1-1v-3.5l4 4v-11l-4 4z")
    }

    /** Live TV: a set with an aerial and a play mark, so it isn't confused with TV Shows. */
    val LiveTv: ImageVector by lazy {
        icon(
            "LiveTv",
            "M21 6h-7.59l3.29-3.29L16 2l-4 4-4-4-.71.71L10.59 6H3c-1.1 0-2 .89-2 2v12c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.11-.9-2-2-2zm0 14H3V8h18v12zM9 10v8l7-4z",
        )
    }

    /** Discover. */
    val Compass: ImageVector by lazy {
        icon(
            "Compass",
            "M12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1c.61 0 1.1-.49 1.1-1.1s-.49-1.1-1.1-1.1zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19z",
        )
    }

    /** Switch Profile. */
    val Person: ImageVector by lazy {
        icon("Person", "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z")
    }
}

/** The symbol for a page or library in the sidebar. */
internal fun iconFor(item: NavDrawerItem): ImageVector =
    when (item) {
        NavDrawerItem.Favorites -> SidebarIcons.Heart
        NavDrawerItem.More -> GlassIcons.MoreHoriz
        NavDrawerItem.Discover -> SidebarIcons.Compass
        is ServerNavDrawerItem -> iconFor(item.type)
    }

/** The symbol for a library of [type]. */
internal fun iconFor(type: CollectionType?): ImageVector =
    when (type) {
        CollectionType.MOVIES -> GlassIcons.Film
        CollectionType.TVSHOWS -> GlassIcons.Tv
        CollectionType.LIVETV -> SidebarIcons.LiveTv
        CollectionType.HOMEVIDEOS, CollectionType.MUSICVIDEOS -> SidebarIcons.Video
        CollectionType.MUSIC -> SidebarIcons.Music
        CollectionType.PLAYLISTS -> SidebarIcons.BulletList
        else -> SidebarIcons.Folder
    }
