package de.hubiplan.app.data

import android.content.Context

/**
 * Pflege der Schlüsselpaare (Härtung H7): Geräteschlüssel erneuern, Schlüsselpaar einer
 * älteren Verbindung nachmelden. Wird von [DeviceTokens] und nach jedem Abruf von `me/` genutzt.
 */
class KeyMaintenance(private val context: Context, private val accounts: Accounts) {

    /** Geräteschlüssel [token] auf [server] erneuern und speichern; null: nicht möglich. */
    suspend fun renew(server: String, token: String): String? {
        val store = accounts.allStores().firstOrNull { it.currentAccount()?.server == server } ?: return null
        val account = store.currentAccount() ?: return null
        // Der gespeicherte Schlüssel ist ein anderer: [token] gehört zu einem Konto, das
        // inzwischen abgemeldet oder neu verbunden wurde. Dessen Anfrage darf nicht mit dem
        // Schlüssel des jetzigen Kontos wiederholt werden. Eine Erneuerung in dieser Sitzung
        // kennt [DeviceTokens] schon und fragt hier gar nicht erst.
        if (account.token != token) return null
        val alias = account.keyAlias ?: return null
        return try {
            val api = Api(server, token)
            val challenge = api.renewChallenge()
            val message = SignedFormat.renewMessage(account.deviceId, challenge)
            val signature = DeviceKeys.sign(alias, message)
            val renewed = api.renew(challenge, signature, DeviceKeys.signPq(alias, message))
            store.ifCurrent(account) { store.setToken(renewed.token); renewed.token }
        } catch (e: ApiException) {
            null
        } catch (e: DeviceKeys.Unavailable) {
            null
        }
    }

    /** Nach `me/`: Schlüsselpaar nachmelden oder Geräteschlüssel erneuern, wenn fällig. */
    suspend fun maintain(store: AccountStore, device: DeviceInfo, expected: Account? = null) {
        val account = expected ?: store.currentAccount() ?: return
        if (device.key == false && account.keyAlias == null) {
            val alias = DeviceKeys.newAlias()
            val public = runCatching {
                DeviceKeys.create(alias, admin = false, strongBox = DeviceKeys.hasStrongBox(context.packageManager))
            }.getOrNull() ?: return
            val ok = runCatching { Api(account.server, account.token).registerDeviceKey(public).key == true }.getOrDefault(false)
            val saved = if (ok) store.ifCurrent(account) { store.setKeyAlias(alias); true } == true else false
            if (!saved) DeviceKeys.delete(alias)
        } else if (device.renewDue && account.keyAlias != null) {
            DeviceTokens.renewIfDue(account.server, account.token)
        }
    }
}
