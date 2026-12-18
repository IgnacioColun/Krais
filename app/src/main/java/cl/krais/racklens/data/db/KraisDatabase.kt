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
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackItem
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
    val updatedAt: Long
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
    val h: Float
)

data class RackWithPorts(
    @Embedded val rack: RackEntity,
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
    ports = ports.map { it.toDomain() }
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
    h = h
)

fun RackItem.toEntity(): RackEntity = RackEntity(
    id = id,
    name = name,
    code = code,
    location = location,
    description = description,
    nfcTagId = nfcTagId,
    imagePath = imagePath,
    updatedAt = updatedAt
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
    h = h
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
    suspend fun upsertPorts(ports: List<PortEntity>)

    @Query("DELETE FROM racks WHERE id = :rackId")
    suspend fun deleteRack(rackId: String)

    @Query("DELETE FROM ports WHERE id = :portId")
    suspend fun deletePort(portId: String)

    @Query("DELETE FROM racks")
    suspend fun clearAllRacks()

    @Transaction
    suspend fun replaceAll(racks: List<RackEntity>, ports: List<PortEntity>) {
        clearAllRacks()
        racks.forEach { upsertRack(it) }
        if (ports.isNotEmpty()) upsertPorts(ports)
    }
}

@Database(entities = [RackEntity::class, PortEntity::class], version = 1, exportSchema = false)
abstract class KraisDatabase : RoomDatabase() {
    abstract fun rackDao(): RackDao

    companion object {
        @Volatile
        private var INSTANCE: KraisDatabase? = null

        fun getInstance(context: Context): KraisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KraisDatabase::class.java,
                    "krais_racks.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
