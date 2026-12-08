package id.juragansaleshub.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

enum class UserRoleType(val label: String) {
    ADMIN("ADMIN"),
    SALES("SALES")
}

enum class SyncState(val badge: String) {
    LOCAL_ONLY("LOCAL_ONLY"),
    PENDING_SYNC("PENDING_SYNC"),
    SYNCED("SYNCED"),
    CONFLICT("CONFLICT"),
    REJECTED("REJECTED")
}

enum class CardStatusType(val label: String) {
    AVAILABLE("available"),
    ASSIGNED("assigned"),
    ACTIVE("active"),
    BLOCKED("blocked"),
    ARCHIVED("archived")
}

@Serializable
data class SalesAccount(
    val id: String,
    val name: String,
    val isActive: Boolean = true
)

@Serializable
data class CardRecord(
    val cardNo: String,
    val group: String, // "cashier" (001-200) or "sales" (201-1000)
    val status: CardStatusType,
    val ownerSalesId: String? = null,
    val branchId: String? = null,
    val branchTransferred: Boolean = false
)

@Serializable
data class ProspectRecord(
    val id: String = UUID.randomUUID().toString(),
    val companyName: String,
    val branchName: String,
    val address: String,
    val contactName: String,
    val phoneRaw: String,
    val phoneNormalized: String,
    val ownerSalesId: String,
    val createdBy: String,
    val syncState: SyncState = SyncState.LOCAL_ONLY,
    val serverNote: String? = null
)

@Serializable
data class PosTxRecord(
    val id: String = UUID.randomUUID().toString(),
    val txId: String,
    val cardNo: String,
    val phoneNormalized: String?,
    val amount: Long,
    val weightKg: Double,
    val status: String // pending | matched | review | unmatched | duplicate
)

@Serializable
data class AuditEntry(
    val id: String = UUID.randomUUID().toString(),
    val actor: String,
    val action: String,
    val target: String,
    val detail: String
)

@Serializable
data class AppStateSnapshot(
    val activeRole: UserRoleType = UserRoleType.ADMIN,
    val activeUserName: String = "Administrator Juragan",
    val activeSalesId: String = "sales-1",
    val salesAccounts: List<SalesAccount> = defaultSales(),
    val cards: List<CardRecord> = defaultCards(),
    val prospects: List<ProspectRecord> = defaultProspects(),
    val posTransactions: List<PosTxRecord> = defaultPos(),
    val audits: List<AuditEntry> = emptyList()
)

private fun defaultSales(): List<SalesAccount> = listOf(
    SalesAccount("sales-1", "Sales 1 (Edi)", true),
    SalesAccount("sales-2", "Sales 2 (Budi)", true),
    SalesAccount("sales-3", "Sales 3 (Rina)", true),
    SalesAccount("sales-4", "Sales 4 (Dedi)", true),
    SalesAccount("sales-5", "Sales 5 (Sari)", true)
)

private fun defaultCards(): List<CardRecord> {
    val list = mutableListOf<CardRecord>()
    list += CardRecord("001", "cashier", CardStatusType.AVAILABLE, null, null, false)
    list += CardRecord("200", "cashier", CardStatusType.AVAILABLE, null, null, false)
    for (n in 201..210) {
        val code = n.toString().padStart(3, '0')
        list += CardRecord(code, "sales", CardStatusType.AVAILABLE, null, null, false)
    }
    return list
}

private fun defaultProspects(): List<ProspectRecord> = listOf(
    ProspectRecord(
        id = "br-001",
        companyName = "CV Berkah Rasa",
        branchName = "Cabang Cibinong",
        address = "Jl. Raya Bogor KM 40",
        contactName = "Pak Budi",
        phoneRaw = "0812-9999-8888",
        phoneNormalized = "6281299998888",
        ownerSalesId = "sales-1",
        createdBy = "Sales 1 (Edi)",
        syncState = SyncState.SYNCED,
        serverNote = "Tersimpan"
    ),
    ProspectRecord(
        id = "br-002",
        companyName = "Bakso Mas Kumis",
        branchName = "Cabang Depok",
        address = "Jl. Margonda Raya No. 25",
        contactName = "Mas Kumis",
        phoneRaw = "+62 857-1122-3344",
        phoneNormalized = "6285711223344",
        ownerSalesId = "sales-2",
        createdBy = "Sales 2 (Budi)",
        syncState = SyncState.LOCAL_ONLY,
        serverNote = "Siap sinkronisasi"
    )
)

private fun defaultPos(): List<PosTxRecord> = listOf(
    PosTxRecord("pos-1", "TX-201", "201", "6281299998888", 1250000, 25.0, "pending"),
    PosTxRecord("pos-2", "TX-202", "202", null, 780000, 15.0, "pending"),
    PosTxRecord("pos-3", "TX-201", "201", "6281299998888", 1250000, 25.0, "duplicate")
)

fun normalizePhoneId(raw: String): String {
    val digits = raw.replace(Regex("[^0-9]"), "")
    if (digits.isEmpty()) return ""
    return when {
        digits.startsWith("0") -> "62" + digits.drop(1)
        else -> digits
    }
}

class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("juragan_sales_hub_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    fun load(): AppStateSnapshot {
        val raw = prefs.getString("snapshot_v1", null) ?: return AppStateSnapshot()
        return runCatching { json.decodeFromString<AppStateSnapshot>(raw) }.getOrElse { AppStateSnapshot() }
    }

    fun save(snapshot: AppStateSnapshot) {
        prefs.edit().putString("snapshot_v1", json.encodeToString(snapshot)).apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = LocalStore(this)
        val initial = store.load()

        setContent {
            MaterialTheme {
                JuraganHubMainScreen(
                    initialSnapshot = initial,
                    onPersist = { store.save(it) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuraganHubMainScreen(
    initialSnapshot: AppStateSnapshot,
    onPersist: (AppStateSnapshot) -> Unit
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(initialSnapshot) }
    var tabIndex by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun updateState(transform: (AppStateSnapshot) -> AppStateSnapshot) {
        val next = transform(state)
        state = next
        onPersist(next)
    }

    val isAdmin = state.activeRole == UserRoleType.ADMIN

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Juragan Sales Hub", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isAdmin) "Mode: ADMIN • Toko Daging Andalan Juragan"
                            else "Mode: ${state.activeUserName} • Lapangan",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                actions = {
                    TextButton(onClick = {
                        updateState { cur ->
                            val nextRole = if (cur.activeRole == UserRoleType.ADMIN) UserRoleType.SALES else UserRoleType.ADMIN
                            val nextName = if (nextRole == UserRoleType.ADMIN) {
                                "Administrator Juragan"
                            } else {
                                cur.salesAccounts.firstOrNull { it.isActive }?.name ?: "Sales 1 (Edi)"
                            }
                            cur.copy(activeRole = nextRole, activeUserName = nextName)
                        }
                        feedback = "Mode pengguna dialihkan."
                    }) {
                        Text(if (isAdmin) "Ke Sales" else "Ke Admin")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    icon = { Icon(Icons.Filled.Storefront, null) },
                    label = { Text("Prospek & WA") }
                )
                NavigationBarItem(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    icon = { Icon(Icons.Filled.CreditCard, null) },
                    label = { Text("Kartu") }
                )
                NavigationBarItem(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    icon = { Icon(Icons.Filled.ReceiptLong, null) },
                    label = { Text("POS & Audit") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isAdmin) {
                // Pemilih akun sales aktif saat di mode Sales
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Akun Sales:", style = MaterialTheme.typography.labelMedium)
                    state.salesAccounts.take(3).forEach { acc ->
                        FilterChip(
                            selected = state.activeSalesId == acc.id,
                            onClick = {
                                updateState {
                                    it.copy(activeSalesId = acc.id, activeUserName = acc.name)
                                }
                            },
                            label = { Text(acc.name.substringBefore(" ")) }
                        )
                    }
                }
            }

            feedback?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { feedback = null }) { Text("Tutup") }
                    }
                }
            }

            when (tabIndex) {
                0 -> ProspectsAndWaTab(
                    state = state,
                    isAdmin = isAdmin,
                    onSaveProspect = { company, branch, address, contact, phone, editId ->
                        val normPhone = normalizePhoneId(phone)
                        if (company.isBlank() || branch.isBlank()) {
                            feedback = "Nama usaha dan cabang wajib diisi."
                            return@ProspectsAndWaTab
                        }
                        if (editId == null) {
                            val dupPhone = normPhone.isNotBlank() && state.prospects.any { it.phoneNormalized == normPhone }
                            val dupAddr = state.prospects.any {
                                it.branchName.equals(branch.trim(), true) && it.address.equals(address.trim(), true)
                            }
                            if (dupPhone || dupAddr) {
                                val conflictItem = ProspectRecord(
                                    companyName = company.trim(),
                                    branchName = branch.trim(),
                                    address = address.trim(),
                                    contactName = contact.trim().ifBlank { "PIC" },
                                    phoneRaw = phone.trim(),
                                    phoneNormalized = normPhone,
                                    ownerSalesId = state.activeSalesId,
                                    createdBy = state.activeUserName,
                                    syncState = SyncState.CONFLICT,
                                    serverNote = "Terdeteksi duplikat HP/alamat"
                                )
                                updateState {
                                    it.copy(
                                        prospects = listOf(conflictItem) + it.prospects,
                                        audits = listOf(
                                            AuditEntry(
                                                actor = it.activeUserName,
                                                action = "DUPLICATE_FLAGGED",
                                                target = branch.trim(),
                                                detail = "Diblokir/ditandai CONFLICT karena duplikat"
                                            )
                                        ) + it.audits
                                    )
                                }
                                feedback = "Terdeteksi duplikat (CONFLICT). Data dicatat dengan status CONFLICT."
                            } else {
                                val newItem = ProspectRecord(
                                    companyName = company.trim(),
                                    branchName = branch.trim(),
                                    address = address.trim(),
                                    contactName = contact.trim().ifBlank { "PIC" },
                                    phoneRaw = phone.trim(),
                                    phoneNormalized = normPhone,
                                    ownerSalesId = state.activeSalesId,
                                    createdBy = state.activeUserName,
                                    syncState = SyncState.LOCAL_ONLY,
                                    serverNote = "Tersimpan lokal (LOCAL_ONLY)"
                                )
                                updateState {
                                    it.copy(
                                        prospects = listOf(newItem) + it.prospects,
                                        audits = listOf(
                                            AuditEntry(
                                                actor = it.activeUserName,
                                                action = "PROSPECT_CREATED",
                                                target = branch.trim(),
                                                detail = "Input prospek baru (${newItem.id.take(8)})"
                                            )
                                        ) + it.audits
                                    )
                                }
                                feedback = "Prospek tersimpan di HP (LOCAL_ONLY) dan bisa langsung di-WA."
                            }
                        } else {
                            updateState { cur ->
                                val updated = cur.prospects.map { item ->
                                    if (item.id == editId) {
                                        item.copy(
                                            companyName = company.trim(),
                                            branchName = branch.trim(),
                                            address = address.trim(),
                                            contactName = contact.trim().ifBlank { item.contactName },
                                            phoneRaw = phone.trim(),
                                            phoneNormalized = normPhone,
                                            syncState = SyncState.LOCAL_ONLY,
                                            serverNote = "Diedit di lapangan, menunggu sinkronisasi"
                                        )
                                    } else item
                                }
                                cur.copy(
                                    prospects = updated,
                                    audits = listOf(
                                        AuditEntry(
                                            actor = cur.activeUserName,
                                            action = "PROSPECT_UPDATED",
                                            target = branch.trim(),
                                            detail = "Perubahan lapangan pada prospek $editId"
                                        )
                                    ) + cur.audits
                                )
                            }
                            feedback = "Perubahan kartu prospek berhasil disimpan."
                        }
                    },
                    onSyncAll = {
                        updateState { cur ->
                            val synced = cur.prospects.map { p ->
                                if (p.syncState == SyncState.LOCAL_ONLY || p.syncState == SyncState.PENDING_SYNC) {
                                    p.copy(syncState = SyncState.SYNCED, serverNote = "Tersinkronkan (idempotent)")
                                } else p
                            }
                            cur.copy(prospects = synced)
                        }
                        feedback = "Antrean lokal berhasil disinkronkan."
                    },
                    onOpenWa = { phoneNorm, branchName ->
                        if (phoneNorm.isBlank()) {
                            feedback = "Nomor HP belum tersedia atau tidak valid."
                        } else {
                            val pesan = "Halo $branchName, salam dari Toko Daging Andalan Juragan."
                            val uri = Uri.parse("https://wa.me/$phoneNorm?text=${Uri.encode(pesan)}")
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    }
                )

                1 -> CardsTab(
                    state = state,
                    isAdmin = isAdmin,
                    onAssign = { cardNo, salesId, reason ->
                        val num = cardNo.toIntOrNull()
                        if (num == null || num in 1..200) {
                            feedback = "DITOLAK: Kartu 001–200 khusus kasir dan tidak boleh dialokasikan ke Sales."
                            return@CardsTab
                        }
                        if (num !in 201..1000) {
                            feedback = "Nomor kartu Sales harus berada pada rentang 201–1000."
                            return@CardsTab
                        }
                        val target = state.cards.find { it.cardNo == cardNo }
                        if (target == null) {
                            feedback = "Kartu #$cardNo tidak ada di daftar sampel (coba 201–210)."
                            return@CardsTab
                        }
                        if (target.status != CardStatusType.AVAILABLE || target.ownerSalesId != null) {
                            feedback = "GAGAL: Kartu #$cardNo sudah dialokasikan dan tidak bisa diklaim ulang."
                            return@CardsTab
                        }
                        val salesAcc = state.salesAccounts.find { it.id == salesId && it.isActive }
                        if (salesAcc == null) {
                            feedback = "Penerima harus akun Sales aktif."
                            return@CardsTab
                        }
                        updateState { cur ->
                            val nextCards = cur.cards.map {
                                if (it.cardNo == cardNo) it.copy(status = CardStatusType.ASSIGNED, ownerSalesId = salesId) else it
                            }
                            cur.copy(
                                cards = nextCards,
                                audits = listOf(
                                    AuditEntry(
                                        actor = cur.activeUserName,
                                        action = "CARD_ASSIGNED",
                                        target = "Kartu #$cardNo",
                                        detail = "Ke ${salesAcc.name} • ${reason.ifBlank { "Alokasi Admin" }}"
                                    )
                                ) + cur.audits
                            )
                        }
                        feedback = "Kartu #$cardNo dialokasikan ke ${salesAcc.name}."
                    },
                    onTransfer = { cardNo, toSalesId, reason, transferBranch ->
                        if (!isAdmin) {
                            feedback = "DITOLAK: Transfer kartu hanya boleh dilakukan Admin."
                            return@CardsTab
                        }
                        if (reason.isBlank()) {
                            feedback = "Alasan transfer kartu wajib diisi."
                            return@CardsTab
                        }
                        val target = state.cards.find { it.cardNo == cardNo }
                        if (target == null || target.ownerSalesId == null) {
                            feedback = "Kartu #$cardNo belum dialokasikan ke Sales mana pun."
                            return@CardsTab
                        }
                        if (target.ownerSalesId == toSalesId) {
                            feedback = "Kartu #$cardNo sudah dimiliki Sales tujuan yang sama."
                            return@CardsTab
                        }
                        val salesAcc = state.salesAccounts.find { it.id == toSalesId && it.isActive }
                        if (salesAcc == null) {
                            feedback = "Tujuan transfer harus akun Sales aktif."
                            return@CardsTab
                        }
                        updateState { cur ->
                            val nextCards = cur.cards.map {
                                if (it.cardNo == cardNo) {
                                    it.copy(
                                        ownerSalesId = toSalesId,
                                        branchTransferred = transferBranch
                                    )
                                } else it
                            }
                            cur.copy(
                                cards = nextCards,
                                audits = listOf(
                                    AuditEntry(
                                        actor = cur.activeUserName,
                                        action = "CARD_TRANSFERRED",
                                        target = "Kartu #$cardNo",
                                        detail = "Ke ${salesAcc.name} • Cabang dipindah: $transferBranch • Alasan: $reason"
                                    )
                                ) + cur.audits
                            )
                        }
                        feedback = "Kartu #$cardNo ditransfer ke ${salesAcc.name} (Cabang CRM: ${if (transferBranch) "Dipindah" else "Tetap"})."
                    }
                )

                else -> PosAndAuditTab(
                    state = state,
                    isAdmin = isAdmin,
                    onReconcile = {
                        if (!isAdmin) {
                            feedback = "Rekonsiliasi POS hanya dapat dijalankan oleh Admin."
                            return@PosAndAuditTab
                        }
                        updateState { cur ->
                            val updatedPos = cur.posTransactions.map { tx ->
                                if (tx.status == "pending") {
                                    if (tx.phoneNormalized == null) tx.copy(status = "review")
                                    else tx.copy(status = "matched")
                                } else tx
                            }
                            cur.copy(
                                posTransactions = updatedPos,
                                audits = listOf(
                                    AuditEntry(
                                        actor = cur.activeUserName,
                                        action = "POS_RECONCILED",
                                        target = "Batch POS",
                                        detail = "Rekonsiliasi otomatis transaksi pending selesai"
                                    )
                                ) + cur.audits
                            )
                        }
                        feedback = "Rekonsiliasi batch POS selesai dijalankan."
                    },
                    onManualSettle = { txId, newStatus, note ->
                        if (!isAdmin) {
                            feedback = "Penetapan manual rekonsiliasi hanya untuk Admin."
                            return@PosAndAuditTab
                        }
                        if (note.isBlank()) {
                            feedback = "Alasan tinjauan (review_note) wajib diisi."
                            return@PosAndAuditTab
                        }
                        updateState { cur ->
                            val nextTx = cur.posTransactions.map {
                                if (it.id == txId) it.copy(status = newStatus) else it
                            }
                            cur.copy(
                                posTransactions = nextTx,
                                audits = listOf(
                                    AuditEntry(
                                        actor = cur.activeUserName,
                                        action = "POS_MANUAL_REVIEW",
                                        target = txId,
                                        detail = "Status -> $newStatus • Alasan: $note"
                                    )
                                ) + cur.audits
                            )
                        }
                        feedback = "Status transaksi $txId ditetapkan menjadi $newStatus."
                    }
                )
            }
        }
    }
}

@Composable
private fun ProspectsAndWaTab(
    state: AppStateSnapshot,
    isAdmin: Boolean,
    onSaveProspect: (String, String, String, String, String, String?) -> Unit,
    onSyncAll: () -> Unit,
    onOpenWa: (String, String) -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var company by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    val visibleProspects = if (isAdmin) state.prospects else state.prospects.filter { it.ownerSalesId == state.activeSalesId }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (editingId == null) "Input Prospek Lapangan" else "Edit Kartu Prospek",
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Nama Badan Usaha") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Nama Cabang / Outlet") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Nama PIC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("No. HP (08xx / +628xx)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                onSaveProspect(company, branch, address, contact, phone, editingId)
                                editingId = null
                                company = ""; branch = ""; address = ""; contact = ""; phone = ""
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (editingId == null) "Simpan" else "Update")
                        }
                        if (editingId != null) {
                            OutlinedButton(onClick = {
                                editingId = null
                                company = ""; branch = ""; address = ""; contact = ""; phone = ""
                            }) {
                                Text("Batal")
                            }
                        }
                        OutlinedButton(onClick = onSyncAll) {
                            Text("Sync")
                        }
                    }
                }
            }
        }

        items(visibleProspects, key = { it.id }) { p ->
            val canEdit = isAdmin || p.ownerSalesId == state.activeSalesId
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${p.branchName} (${p.companyName})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        SuggestionChip(onClick = {}, label = { Text(p.syncState.badge) })
                    }
                    Text("HP: ${p.phoneRaw} -> ${p.phoneNormalized}", style = MaterialTheme.typography.bodySmall)
                    Text("PIC: ${p.contactName} • Sales: ${p.createdBy}", style = MaterialTheme.typography.bodySmall)
                    p.serverNote?.let { Text("Catatan: $it", style = MaterialTheme.typography.bodySmall) }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onOpenWa(p.phoneNormalized, p.branchName) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Kirim WA")
                        }
                        if (canEdit) {
                            OutlinedButton(
                                onClick = {
                                    editingId = p.id
                                    company = p.companyName
                                    branch = p.branchName
                                    address = p.address
                                    contact = p.contactName
                                    phone = p.phoneRaw
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Edit")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsTab(
    state: AppStateSnapshot,
    isAdmin: Boolean,
    onAssign: (String, String, String) -> Unit,
    onTransfer: (String, String, String, Boolean) -> Unit
) {
    var modeTransfer by remember { mutableStateOf(false) }
    var cardNo by remember { mutableStateOf("201") }
    var selectedSalesId by remember { mutableStateOf(state.salesAccounts.first().id) }
    var reason by remember { mutableStateOf("") }
    var transferBranch by remember { mutableStateOf(false) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Alokasi & Transfer Kartu (201–1000)", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !modeTransfer, onClick = { modeTransfer = false }, label = { Text("Alokasi") })
                        FilterChip(selected = modeTransfer, onClick = { modeTransfer = true }, label = { Text("Transfer") })
                    }
                    OutlinedTextField(
                        value = cardNo,
                        onValueChange = { if (it.length <= 3) cardNo = it.filter(Char::isDigit) },
                        label = { Text("Nomor Kartu (001–200 Kasir / 201–1000 Sales)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Pilih Sales Aktif:", style = MaterialTheme.typography.labelMedium)
                    state.salesAccounts.filter { it.isActive }.forEach { acc ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(selected = selectedSalesId == acc.id, onClick = { selectedSalesId = acc.id })
                            Text(acc.name)
                        }
                    }
                    if (modeTransfer) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pindahkan kepemilikan cabang CRM", modifier = Modifier.weight(1f))
                            Switch(checked = transferBranch, onCheckedChange = { transferBranch = it })
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (modeTransfer) "Alasan Transfer (Wajib)" else "Catatan Alokasi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (modeTransfer) onTransfer(cardNo, selectedSalesId, reason, transferBranch)
                            else onAssign(cardNo, selectedSalesId, reason)
                        },
                        enabled = isAdmin,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (!isAdmin) "Khusus Admin"
                            else if (modeTransfer) "Proses Transfer Kartu"
                            else "Simpan Alokasi Kartu"
                        )
                    }
                }
            }
        }

        items(state.cards, key = { it.cardNo }) { c ->
            val ownerName = state.salesAccounts.find { it.id == c.ownerSalesId }?.name ?: "Belum dialokasikan"
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("#${c.cardNo} • ${c.group.uppercase()} • ${c.status.label}", fontWeight = FontWeight.Bold)
                        Text("Owner: $ownerName", style = MaterialTheme.typography.bodySmall)
                        if (c.branchTransferred) {
                            Text("Kepemilikan cabang CRM: Dipindahkan", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosAndAuditTab(
    state: AppStateSnapshot,
    isAdmin: Boolean,
    onReconcile: () -> Unit,
    onManualSettle: (String, String, String) -> Unit
) {
    var reviewNote by remember { mutableStateOf("") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rekonsiliasi POS & Log Audit", fontWeight = FontWeight.Bold)
                    Button(onClick = onReconcile, enabled = isAdmin, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isAdmin) "Jalankan Rekonsiliasi Otomatis POS" else "Khusus Admin")
                    }
                    OutlinedTextField(
                        value = reviewNote,
                        onValueChange = { reviewNote = it },
                        label = { Text("Alasan Penetapan Manual Admin (Wajib)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(state.posTransactions, key = { it.id }) { tx ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${tx.txId} • Kartu #${tx.cardNo} • Status: ${tx.status.uppercase()}", fontWeight = FontWeight.Bold)
                    Text("HP: ${tx.phoneNormalized ?: "(Kosong -> review)"} • Berat: ${tx.weightKg} kg", style = MaterialTheme.typography.bodySmall)
                    if (isAdmin) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onManualSettle(tx.id, "matched", reviewNote) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text("Match") }
                            OutlinedButton(
                                onClick = { onManualSettle(tx.id, "unmatched", reviewNote) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text("Unmatched") }
                        }
                    }
                }
            }
        }

        item {
            Text("Riwayat Audit (${state.audits.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        }

        items(state.audits, key = { it.id }) { a ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("${a.action} • ${a.target}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text("${a.actor}: ${a.detail}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
