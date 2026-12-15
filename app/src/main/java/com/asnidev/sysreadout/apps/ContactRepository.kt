package com.asnidev.sysreadout.apps

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.asnidev.sysreadout.data.ContactAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ContactEntry(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val aliases: List<String>,
    val number: String?,
)

class ContactRepository(private val context: Context) {
    private val _contacts = MutableStateFlow<List<ContactEntry>>(emptyList())
    val contacts: StateFlow<List<ContactEntry>> = _contacts.asStateFlow()

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED

    fun refresh() {
        if (!hasPermission()) {
            _contacts.value = emptyList()
            return
        }
        val list = runCatching {
            val map = linkedMapOf<String, ContactEntry>()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { cursor ->
                val iId = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val iKey = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val iName = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val iNum = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val lk = cursor.getString(iKey) ?: continue
                    val name = cursor.getString(iName)?.takeIf { it.isNotBlank() } ?: continue
                    val num = cursor.getString(iNum)?.takeIf { it.isNotBlank() }
                    val id = cursor.getLong(iId)
                    if (!map.containsKey(lk)) {
                        map[lk] = ContactEntry(id, lk, name, emptyList(), num)
                    }
                }
            }
            map.values.toList()
        }.getOrDefault(emptyList())
        _contacts.value = list
    }

    fun open(entry: ContactEntry, action: ContactAction): Boolean = runCatching {
        val intent = when {
            action == ContactAction.CALL && !entry.number.isNullOrBlank() ->
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(entry.number)}"))
            action == ContactAction.TEXT && !entry.number.isNullOrBlank() ->
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(entry.number)}"))
            else -> {
                val uri = ContactsContract.Contacts.getLookupUri(entry.id, entry.lookupKey)
                Intent(Intent.ACTION_VIEW, uri)
            }
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
