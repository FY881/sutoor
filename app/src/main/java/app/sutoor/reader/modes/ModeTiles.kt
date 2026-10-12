package app.sutoor.reader.modes

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** §4 Quick Settings tiles: toggle a mode from the notification shade (settings restore on exit like everywhere else). */
abstract class ModeTileService(private val mode: ReadingMode) : TileService() {
    override fun onStartListening() { ModeController.init(this); refresh() }
    override fun onClick() { ModeController.toggle(this, mode); refresh() }
    private fun refresh() {
        val t = qsTile ?: return
        t.state = if (ModeController.isOn(mode)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }
}

class FocusTileService : ModeTileService(ReadingMode.FOCUS)
class NightTileService : ModeTileService(ReadingMode.NIGHT)
