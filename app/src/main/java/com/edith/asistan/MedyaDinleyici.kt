package com.edith.asistan

import android.service.notification.NotificationListenerService

/**
 * Boş bir bildirim dinleyicisi: yalnızca kullanıcı "bildirim erişimi" verdiğinde, çalan müziğin şarkı adını
 * okuyabilmek ve oynatmayı doğrudan denetleyebilmek için gerekir. Bildirim içeriği okunmaz, saklanmaz.
 */
class MedyaDinleyici : NotificationListenerService()
