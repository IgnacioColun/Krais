package cl.krais.racklens.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.RackUnitType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "racks")
data class RackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val code: String,
    val location: String,
    val description: String,
    val nfcTagId: String,
    val imagePath: String,
    val updatedAt: Long,
    val totalU: Int = 12,
    val blueprintSource: String = "Manual"
)

@Entity(
    tableName = "rack_units",
    foreignKeys = [
        ForeignKey(
            entity = RackEntity::class,
            parentColumns = ["id"],
            childColumns = ["rackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["rackId"])]
)
data class RackUnitEntity(
    @PrimaryKey val id: String,
    val rackId: String,
    val sortOrder: Int,
    val unitType: String,
    val name: String,
    val modelHint: String,
    val uHeight: Int,
    val portCount: Int,
    val sfpCount: Int,
    val layout: String,
    val blocks: Int,
    val hasPoe: Boolean,
    val notes: String
)

@Entity(
    tableName = "ports",
    foreignKeys = [
        ForeignKey(
            entity = RackEntity::class,
            parentColumns = ["id"],
            childColumns = ["rackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["rackId"])]
)
data class PortEntity(
    @PrimaryKey val id: String,
    val rackId: String,
    val label: String,
    val deviceGroup: String,
    val type: String,
    val status: String,
    val vlan: String,
    val vlanName: String,
    val ip: String,
    val mac: String,
    val device: String,
    val office: String,
    val cable: String,
    val poe: String,
    val speed: String,
    val linkedPortId: String,
    val notes: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val unitId: String = "",
    val slotIndex: Int = 0,
    val wallOutlet: String = ""
)

data class RackWithPorts(
    @Embedded val rack: RackEntity,
    @Relation(parentColumn = "id", entityColumn = "rackId")
    val units: List<RackUnitEntity>,
    @Relation(parentColumn = "id", entityColumn = "rackId")
    val ports: List<PortEntity>
)

fun RackWithPorts.toDomain(): RackItem = RackItem(
    id = rack.id,
    name = rack.name,
    code = rack.code,
    location = rack.location,
    description = rack.description,
    nfcTagId = rack.nfcTagId,
    imagePath = rack.imagePath,
    updatedAt = rack.updatedAt,
    totalU = rack.totalU,
    blueprintSource = rack.blueprintSource,
    units = units.sortedBy { it.sortOrder }.map { it.toDomain() },
    ports = ports.sortedWith(compareBy({ it.slotIndex }, { it.label })).map { it.toDomain() }
)

fun RackUnitEntity.toDomain(): RackUnitItem = RackUnitItem(
    id = id,
    rackId = rackId,
    sortOrder = sortOrder,
    unitType = RackUnitType.fromKey(unitType),
    name = name,
    modelHint = modelHint,
    uHeight = uHeight,
    portCount = portCount,
    sfpCount = sfpCount,
    layout = MatrixLayout.fromName(layout),
    blocks = blocks,
    hasPoe = hasPoe,
    notes = notes
)

fun PortEntity.toDomain(): PortItem = PortItem(
    id = id,
    rackId = rackId,
    label = label,
    deviceGroup = deviceGroup,
    type = type,
    status = status,
    vlan = vlan,
    vlanName = vlanName,
    ip = ip,
    mac = mac,
    device = device,
    office = office,
    cable = cable,
    poe = poe,
    speed = speed,
    linkedPortId = linkedPortId,
    notes = notes,
    x = x,
    y = y,
    w = w,
    h = h,
    unitId = unitId,
    slotIndex = slotIndex,
    wallOutlet = wallOutlet
)

fun RackItem.toEntity(): RackEntity = RackEntity(
    id = id,
    name = name,
    code = code,
    location = location,
    description = description,
    nfcTagId = nfcTagId,
    imagePath = imagePath,
    updatedAt = updatedAt,
    totalU = totalU,
    blueprintSource = blueprintSource
)

fun RackUnitItem.toEntity(): RackUnitEntity = RackUnitEntity(
    id = id,
    rackId = rackId,
    sortOrder = sortOrder,
    unitType = unitType.key,
    name = name,
    modelHint = modelHint,
    uHeight = uHeight,
    portCount = portCount,
    sfpCount = sfpCount,
    layout = layout.name,
    blocks = blocks,
    hasPoe = hasPoe,
    notes = notes
)

fun PortItem.toEntity(): PortEntity = PortEntity(
    id = id,
    rackId = rackId,
    label = label,
    deviceGroup = deviceGroup,
    type = type,
    status = status,
    vlan = vlan,
    vlanName = vlanName,
    ip = ip,
    mac = mac,
    device = device,
    office = office,
    cable = cable,
    poe = poe,
    speed = speed,
    linkedPortId = linkedPortId,
    notes = notes,
    x = x,
    y = y,
    w = w,
    h = h,
    unitId = unitId,
    slotIndex = slotIndex,
    wallOutlet = wallOutlet
)

@Dao
interface RackDao {
    @Transaction
    @Query("SELECT * FROM racks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RackWithPorts>>

    @Query("SELECT COUNT(*) FROM racks")
    suspend fun countRacks(): Int

    @Transaction
    @Query("SELECT * FROM racks ORDER BY updatedAt DESC")
    suspend fun getAllSnapshot(): List<RackWithPorts>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRack(rack: RackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnits(units: List<RackUnitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPorts(ports: List<PortEntity>)

    @Query("DELETE FROM racks WHERE id = :rackId")
    suspend fun deleteRack(rackId: String)

    @Query("DELETE FROM rack_units WHERE rackId = :rackId")
    suspend fun deleteUnitsByRack(rackId: String)

    @Query("DELETE FROM ports WHERE rackId = :rackId")
    suspend fun deletePortsByRack(rackId: String)

    @Query("DELETE FROM ports WHERE id = :portId")
    suspend fun deletePort(portId: String)

    @Query("DELETE FROM racks")
    suspend fun clearAllRacks()

    @Transaction
    suspend fun saveRackGraph(
        rack: RackEntity,
        units: List<RackUnitEntity>,
        ports: List<PortEntity>
    ) {
        upsertRack(rack)
        deleteUnitsByRack(rack.id)
        deletePortsByRack(rack.id)
        if (units.isNotEmpty()) upsertUnits(units)
        if (ports.isNotEmpty()) upsertPorts(ports)
    }

    @Transaction
    suspend fun replaceAll(
        racks: List<RackEntity>,
        units: List<RackUnitEntity>,
        ports: List<PortEntity>
    ) {
        clearAllRacks()
        racks.forEach { upsertRack(it) }
        if (units.isNotEmpty()) upsertUnits(units)
        if (ports.isNotEmpty()) upsertPorts(ports)
    }
}

@Database(
    entities = [RackEntity::class, RackUnitEntity::class, PortEntity::class],
    version = 2,
    exportSchema = false
)
abstract class KraisDatabase : RoomDatabase() {
    abstract fun rackDao(): RackDao

    companion object {
        @Volatile
        private var INSTANCE: KraisDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE racks ADD COLUMN totalU INTEGER NOT NULL DEFAULT 12")
                db.execSQL("ALTER TABLE racks ADD COLUMN blueprintSource TEXT NOT NULL DEFAULT 'Manual'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS rack_units (
                        id TEXT NOT NULL PRIMARY KEY,
                        rackId TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        unitType TEXT NOT NULL,
                        name TEXT NOT NULL,
                        modelHint TEXT NOT NULL,
                        uHeight INTEGER NOT NULL,
                        portCount INTEGER NOT NULL,
                        sfpCount INTEGER NOT NULL,
                        layout TEXT NOT NULL,
                        blocks INTEGER NOT NULL,
                        hasPoe INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        FOREIGN KEY(rackId) REFERENCES racks(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rack_units_rackId ON rack_units(rackId)")
                db.execSQL("ALTER TABLE ports ADD COLUMN unitId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ports ADD COLUMN slotIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ports ADD COLUMN wallOutlet TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): KraisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KraisDatabase::class.java,
                    "krais_racks.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
