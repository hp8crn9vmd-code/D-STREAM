package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone

/**
 * Local, read-only lookup for a single voice action. Call on a worker thread.
 * No persistent cache, network requests, contact logging or silent partial results.
 */
internal class AndroidVoiceContacts(private val context: Context) {
    companion object { private const val MAX_ROWS = 10_000 }

    fun resolve(name: String): VoiceContact.Result {
        val incomplete = VoiceContact.Result.Rejected(VoiceContact.Failure.INCOMPLETE)
        if (Looper.myLooper() == Looper.getMainLooper()) return incomplete
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return incomplete
        if (name.isBlank() || name.length > 200 || name.any { it.isISOControl() })
            return VoiceContact.Result.Rejected(VoiceContact.Failure.INVALID)
        return runCatching {
            val rows = ArrayList<VoiceContact.Row>()
            val cursor = context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER),
                null, null, null
            ) ?: return incomplete
            cursor.use {
                while (it.moveToNext()) {
                    if (rows.size >= MAX_ROWS) return incomplete
                    rows.add(VoiceContact.Row(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty()))
                }
            }
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
                return incomplete
            VoiceContact.resolve(name, rows, complete = true)
        }.getOrDefault(incomplete)
    }
}
