package com.landlordspaces.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.URLEncoder

/** Everything the screens read or change goes through here, so a screen never talks to the network directly. */
class Repo(val session: Session) {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** True while the screen is showing saved data because the phone is offline. */
    var offline: Boolean
        get() = session.offline
        set(v) { session.offline = v }

    /** Fetch fresh data and remember it; if the phone is offline, fall back to what was remembered. */
    private fun cached(key: String, fetch: () -> JSONObject): JSONObject {
        try {
            val j = fetch()
            session.cachePut(key, j.toString())
            offline = false
            return j
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            val old = session.cacheGet(key) ?: throw e
            offline = true
            return JSONObject(old)
        }
    }

    fun listings(query: String, market: String, cat: String, sort: String, city: String, page: Int, extra: String = ""): Pair<List<Listing>, JSONObject> {
        val p = StringBuilder("/listings?page=$page&per=12")
        if (query.isNotBlank()) p.append("&q=").append(enc(query.trim()))
        if (market.isNotEmpty()) p.append("&market=").append(market)
        if (cat.isNotEmpty()) p.append("&cat=").append(cat)
        if (sort.isNotEmpty()) p.append("&sort=").append(sort)
        if (city.isNotEmpty()) p.append("&city=").append(enc(city))
        p.append(extra)
        val path = p.toString()
        val j = if (page == 1 && extra.isEmpty()) cached("l:" + path) { session.open("GET", path) } else session.open("GET", path)
        return Pair(j.optJSONArray("listings").objects().map { Listing.from(it) }, j)
    }

    fun detail(key: String): Detail = Detail.from(cached("d:$key") { session.open("GET", "/listings/" + enc(key)) })
    fun meta(): Pair<List<String>, List<String>> {
        val j = session.open("GET", "/meta")
        return Pair(j.optJSONArray("cities").strings(), j.optJSONArray("types").strings())
    }
    fun saved(): List<Listing> = session.call("GET", "/saved").optJSONArray("listings").objects().map { Listing.from(it) }
    fun toggleSave(id: Int): Boolean {
        return try {
            val s = session.callSite("POST", "/api/favourite/$id", JSONObject()).optBoolean("saved")
            session.cachePut("sv:$id", if (s) "1" else "0")
            s
        } catch (e: java.io.IOException) {
            val now = session.cacheGet("sv:$id") != "1"
            session.enqueue("POST", "/api/favourite/$id", JSONObject())
            session.cachePut("sv:$id", if (now) "1" else "0")
            offline = true
            now
        }
    }
    fun listingForm(): JSONObject = session.call("GET", "/listing-form")
    fun home(): JSONObject = cached("home") { session.call("GET", "/home") }
    fun conversations(): List<Convo> = session.call("GET", "/conversations").optJSONArray("conversations").objects().map { Convo.from(it) }
    fun thread(id: Int): Triple<String, String, List<Msg>> {
        val j = session.call("GET", "/conversations/$id")
        val c = j.getJSONObject("conversation")
        val other = c.optJSONObject("other") ?: JSONObject()
        val prop = c.optJSONObject("property")
        return Triple(other.str("name"), prop?.str("title") ?: "", j.optJSONArray("messages").objects().map { Msg.from(it) })
    }
    fun send(conv: Int, text: String) {
        val b = JSONObject().put("body", text)
        try {
            session.callSite("POST", "/api/message/$conv", b)
        } catch (e: java.io.IOException) {
            session.enqueue("POST", "/api/message/$conv", b)
            offline = true
        }
    }
    fun enquire(propertyId: Int, text: String): Int =
        session.callSite("POST", "/api/connect/$propertyId", JSONObject().put("message", text)).optInt("conversation_id")
    fun notifications(): List<Notice> = session.call("GET", "/notifications").optJSONArray("notifications").objects().map { Notice.from(it) }
    fun markAllRead() { session.call("POST", "/notifications/read", JSONObject()) }
    fun workspace(): JSONObject = session.call("GET", "/workspace")
    fun me(): JSONObject = session.call("GET", "/me").getJSONObject("user")
    fun config(): JSONObject = Api.request("GET", "/config")

    /** Asks the website's own assistant; the app sends the last few turns so follow-up questions make sense. */
    /** v3.30.34: "Did this help?" under one of Max's answers. */
    fun guideRate(id: Long, up: Boolean): JSONObject {
        val b = JSONObject().put("id", id).put("up", if (up) 1 else 0)
        return if (session.signedIn()) session.callSite("POST", "/api/guide/rate", b) else Api.request("POST", "/guide/rate", b)
    }
    fun guide(question: String, history: List<Pair<String, String>>, about: AskAiRoute? = null): JSONObject {
        val h = org.json.JSONArray()
        history.takeLast(10).forEach { (role, text) -> h.put(JSONObject().put("role", role).put("text", text)) }
        val b = JSONObject().put("q", question).put("history", h)
        b.put("rich", 1) // v3.30.34: steps, facts and tips
        if (about != null) b.put("context", JSONObject().put("type", about.type).put("id", about.id).put("values", JSONObject(about.values)))
        return if (session.signedIn()) session.callSite("POST", "/api/guide", b) else Api.request("POST", "/guide", b) // visitors ask without an account
    }
    fun tenants(): JSONObject = session.call("GET", "/tenants")
    fun saveProfile(name: String, phone: String, city: String): JSONObject =
        session.call("POST", "/profile", JSONObject().put("name", name).put("phone", phone).put("city", city))
    fun sessions(): List<JSONObject> = session.call("GET", "/sessions").optJSONArray("sessions").objects()
    // v3.30.0 (website phase 626): profile photo, password and two-step sign-in, natively
    fun security(): JSONObject = session.fresh("GET", "/security")
    /** A password change signs every other device out; this phone gets its new sign-in in the answer and keeps it. */
    fun changePassword(current: String, password: String, confirm: String): JSONObject {
        val r = session.fresh("POST", "/security/password", JSONObject().put("current", current).put("password", password).put("confirm", confirm))
        r.optJSONObject("tokens")?.let { t -> val a = t.optString("access_token"); val f = t.optString("refresh_token"); if (a.isNotEmpty() && f.isNotEmpty()) { session.access = a; session.refresh = f } }
        return r
    }
    fun twoFaBegin(): JSONObject = session.fresh("POST", "/security/2fa/begin", JSONObject())
    fun twoFaEnable(code: String): JSONObject = session.fresh("POST", "/security/2fa/enable", JSONObject().put("code", code))
    fun twoFaDisable(password: String, code: String): JSONObject = session.fresh("POST", "/security/2fa/disable", JSONObject().put("password", password).put("code", code))
    fun twoFaBackup(password: String): JSONObject = session.fresh("POST", "/security/2fa/backup", JSONObject().put("password", password))
    fun twoFaCancel(): JSONObject = session.fresh("POST", "/security/2fa/cancel", JSONObject())
    fun uploadPhoto(file: java.io.File, mime: String): JSONObject = session.siteUpload("/api/mobile/v1/profile/photo", "photo", file, mime, "")
    fun removePhoto(): JSONObject = session.fresh("DELETE", "/profile/photo")
    fun revokeAll() { session.call("POST", "/sessions/revoke-all", JSONObject()) }

    fun saveSearch(name: String, query: JSONObject, alerts: Boolean): Int {
        val id = session.callSite("POST", "/api/saved-searches", JSONObject().put("name", name).put("query", query)).optInt("id")
        if (alerts && id > 0) session.callSite("POST", "/api/saved-searches/$id/alerts", JSONObject().put("alerts", true))
        return id
    }
    fun report(propertyId: Int, reason: String): String =
        session.callSite("POST", "/api/report", JSONObject().put("target_type", "property").put("target_id", propertyId).put("reason", reason)).optString("message", "Thank you. We will review it.")

    fun studio(status: String): JSONObject = session.call("GET", "/studio?status=$status")
    fun setListingStatus(id: Int, status: String): JSONObject = session.call("POST", "/listings/$id/status", JSONObject().put("status", status))

    class ChatInfo(
        val name: String, val avatar: String, val verified: Boolean, val otherId: Int,
        val propId: Int, val propTitle: String, val propSlug: String, val propPrice: String, val propCover: String, val msgs: List<Msg>,
    )
    fun chat(id: Int): ChatInfo = chatFrom(session.call("GET", "/conversations/$id"))
    // v3.14.0: the last copy kept on the phone, so screens open straight onto it (like WhatsApp) while fresh data loads.
    fun chatCopy(id: Int): ChatInfo? = try { session.peek("/conversations/$id")?.let { chatFrom(it) } } catch (e: Exception) { null }
    fun savedCopy(): List<Listing> = try { session.peek("/saved")?.optJSONArray("listings").objects().map { Listing.from(it) } } catch (e: Exception) { emptyList() }
    fun conversationsCopy(): List<Convo> = try { session.peek("/conversations")?.optJSONArray("conversations").objects().map { Convo.from(it) } } catch (e: Exception) { emptyList() }
    fun notificationsCopy(): List<Notice> = try { session.peek("/notifications")?.optJSONArray("notifications").objects().map { Notice.from(it) } } catch (e: Exception) { emptyList() }
    private fun chatFrom(j: JSONObject): ChatInfo {
        val c = j.getJSONObject("conversation")
        val o = c.optJSONObject("other") ?: JSONObject()
        val p = c.optJSONObject("property")
        val price = if (p == null) "" else money(p.optDouble("price", 0.0), p.str("currency").ifEmpty { "NGN" }) + (if (p.str("price_period").isNotEmpty()) "/" + p.str("price_period") else "")
        return ChatInfo(o.str("name"), img(o.str("avatar")), o.optBoolean("verified"), o.optInt("id"),
            p?.optInt("id") ?: 0, p?.str("title") ?: "", p?.str("slug") ?: "", price, img(p?.str("cover") ?: ""), j.optJSONArray("messages").objects().map { Msg.from(it) })
    }
    fun account(): JSONObject = session.call("GET", "/account")
    fun sendFile(conv: Int, file: java.io.File, mime: String, text: String) { session.siteUpload("/api/message/$conv", "file", file, mime, text) }
    fun blockUser(userId: Int) { session.callSite("POST", "/api/block/$userId", JSONObject()) }
    fun reportUser(userId: Int, reason: String): String =
        session.callSite("POST", "/api/report", JSONObject().put("target_type", "user").put("target_id", userId).put("reason", reason)).optString("message", "Thank you. We will review it.")

    // ---- v2.0: wallet, read from the website's ledger (phase 583). Never cached: money must always be live.
    fun wallet(): JSONObject = session.fresh("GET", "/wallet")
    fun walletTxns(page: Int, category: String = ""): JSONObject =
        session.fresh("GET", "/wallet/transactions?per=25&page=$page" + (if (category.isNotEmpty()) "&category=" + enc(category) else ""))
    fun walletTx(ref: String): JSONObject = session.fresh("GET", "/wallet/transactions/" + enc(ref)).getJSONObject("tx")
    /** One withdrawal. The key is made once per attempt, so a retry after a dropped connection can never send it twice. */
    fun withdraw(amount: Double, currency: String, bankId: Int, key: String): JSONObject =
        session.fresh("POST", "/wallet/withdraw", JSONObject().put("amount", amount).put("currency", currency).put("bank_id", bankId).put("idempotency_key", key))
}
