package com.chief.assistant.data.contacts

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class ContactEntry(
    val id: Long,
    val displayName: String,
    val phones: List<PhoneEntry>
)

data class PhoneEntry(val number: String, val label: String)

/**
 * ContactRepository — reads device contacts, fuzzy-matches by name.
 *
 * Privacy: only accessed on demand (during a "call X" command).
 * Nothing is cached or stored. Read is scoped to display name + phone.
 */
@Singleton
class ContactRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object { private const val TAG = "ContactRepository" }

    fun findByName(query: String): List<ContactEntry> {
        val results = mutableListOf<ContactEntry>()
        val cr: ContentResolver = context.contentResolver

        val cursor = cr.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.HAS_PHONE_NUMBER
            ),
            "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ?",
            arrayOf("%${query.trim()}%"),
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        ) ?: return results

        cursor.use {
            while (it.moveToNext()) {
                val id   = it.getLong(0)
                val name = it.getString(1) ?: continue
                if (it.getInt(2) == 0) continue
                val phones = loadPhones(cr, id)
                if (phones.isEmpty()) continue
                if (nameMatches(name, query)) {
                    results.add(ContactEntry(id, name, phones))
                }
            }
        }

        return results.sortedByDescending { scoreName(it.displayName, query) }
    }

    private fun loadPhones(cr: ContentResolver, contactId: Long): List<PhoneEntry> {
        val out = mutableListOf<PhoneEntry>()
        val cursor = cr.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE
            ),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()), null
        ) ?: return out
        cursor.use {
            while (it.moveToNext()) {
                val num   = it.getString(0) ?: continue
                val label = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, it.getInt(1), "Other").toString()
                out.add(PhoneEntry(num, label))
            }
        }
        return out
    }

    private fun nameMatches(name: String, query: String): Boolean {
        val n = name.lowercase(); val q = query.lowercase().trim()
        return n.contains(q) || n.split(" ").any { it.startsWith(q) }
    }

    private fun scoreName(name: String, query: String): Int {
        val n = name.lowercase(); val q = query.lowercase().trim()
        return when { n == q -> 3; n.startsWith(q) -> 2; n.contains(q) -> 1; else -> 0 }
    }

    fun initiateCall(context: Context, number: String) {
        val clean = number.replace(Regex("[^+\\d]"), "")
        Log.d(TAG, "Initiating call to $clean")
        context.startActivity(
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$clean"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
