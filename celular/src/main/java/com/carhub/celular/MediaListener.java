package com.carhub.celular;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;

import java.util.List;

/**
 * Só existe para o Android deixar o CarHub enxergar o que está tocando (Spotify etc.).
 * O usuário libera em "Acesso a notificações". Não lê o conteúdo das notificações.
 */
public class MediaListener extends NotificationListenerService {

    public static boolean granted(Context c) {
        try {
            String list = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return list != null && list.contains(new ComponentName(c, MediaListener.class).flattenToString());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Sessão de mídia ativa mais relevante (a primeira da lista é a mais recente). */
    public static MediaController current(Context c) {
        if (!granted(c)) return null;
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> l = m.getActiveSessions(new ComponentName(c, MediaListener.class));
            for (MediaController mc : l) {
                if (!mc.getPackageName().equals(c.getPackageName())) return mc;
            }
        } catch (Throwable t) {
            new Store(c).event("Sessões de mídia indisponíveis: " + t);
        }
        return null;
    }
}
