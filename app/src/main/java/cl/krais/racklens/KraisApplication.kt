package cl.krais.racklens

import android.app.Application
import cl.krais.racklens.data.repository.RackRepository
import cl.krais.racklens.data.repository.SettingsDataStore

class KraisApplication : Application() {
    val rackRepository: RackRepository by lazy { RackRepository(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
}
