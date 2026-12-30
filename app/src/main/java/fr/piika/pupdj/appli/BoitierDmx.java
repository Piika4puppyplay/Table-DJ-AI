package fr.piika.pupdj.appli;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.*;
import android.os.Build;

/**
 * Boîtier DMX USB (type ENTTEC DMX USB Pro, puce FTDI) branché au téléphone en USB-C (OTG).
 * Il pilote un projecteur RGB et une machine à fumée. Aucune permission dans le manifeste :
 * Android demande l'accord au branchement. Sans boîtier, tout ce qui en dépend est grisé.
 * Pas encore essayé avec du vrai matériel : à vérifier le jour où il y en a un.
 */
final class BoitierDmx {
    private static final String ACTION = "fr.piika.pupdj.USB_DMX";
    private final Context ctx; private final UsbManager usb;
    private volatile UsbDeviceConnection cnx; private volatile UsbEndpoint sortie; private UsbInterface itf;
    private volatile String etat = "Aucun boîtier DMX USB branché.";
    private volatile boolean demande;

    BoitierDmx(Context c) {
        ctx = c.getApplicationContext(); usb = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        BroadcastReceiver rec = new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { demande = false; chercher(); } };
        IntentFilter f = new IntentFilter(ACTION); f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rec, f, Context.RECEIVER_NOT_EXPORTED); else ctx.registerReceiver(rec, f);
    }

    boolean branche() { return cnx != null; }
    String etat() { return etat; }

    /** Cherche un boîtier (puce FTDI 0403) ; demande l'accord d'Android si besoin. */
    synchronized void chercher() {
        if (usb == null) { etat = "USB indisponible sur ce téléphone."; return; }
        UsbDevice trouve = null;
        for (UsbDevice d : usb.getDeviceList().values()) if (d.getVendorId() == 0x0403) { trouve = d; break; }
        if (trouve == null) { fermer(); etat = "Aucun boîtier DMX USB branché."; return; }
        if (cnx != null) return;
        if (!usb.hasPermission(trouve)) {
            if (!demande) {
                demande = true;
                Intent i = new Intent(ACTION).setPackage(ctx.getPackageName());
                int fl = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
                usb.requestPermission(trouve, PendingIntent.getBroadcast(ctx, 0, i, fl));
            }
            etat = "Boîtier trouvé : accepte la demande d'Android."; return;
        }
        try {
            UsbInterface in = trouve.getInterface(0); UsbEndpoint ep = null;
            for (int k = 0; k < in.getEndpointCount(); k++) { UsbEndpoint e = in.getEndpoint(k); if (e.getDirection() == UsbConstants.USB_DIR_OUT && e.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) ep = e; }
            UsbDeviceConnection c = usb.openDevice(trouve);
            if (c == null || ep == null || !c.claimInterface(in, true)) { if (c != null) c.close(); etat = "Boîtier refusé : ce n'est pas un DMX USB Pro compatible."; return; }
            c.controlTransfer(0x40, 0, 0, 0, null, 0, 500);      // remise à zéro FTDI
            c.controlTransfer(0x40, 2, 0, 0, null, 0, 500);      // pas de contrôle de flux
            itf = in; sortie = ep; cnx = c; etat = "Boîtier DMX branché (" + trouve.getProductName() + ").";
        } catch (RuntimeException e) { fermer(); etat = "Boîtier DMX en panne : " + e.getMessage(); }
    }

    /** Envoie les 512 canaux (paquet « Output Only Send DMX » du protocole Pro). */
    void envoyer(byte[] canaux) {
        UsbDeviceConnection c = cnx; UsbEndpoint e = sortie; if (c == null || e == null) return;
        int n = 513; byte[] p = new byte[n + 5];
        p[0] = 0x7E; p[1] = 6; p[2] = (byte) (n & 0xFF); p[3] = (byte) (n >> 8); p[4] = 0;
        System.arraycopy(canaux, 0, p, 5, 512); p[n + 4] = (byte) 0xE7;
        if (c.bulkTransfer(e, p, p.length, 100) < 0) { fermer(); etat = "Boîtier DMX débranché ou en panne."; }
    }

    synchronized void fermer() {
        UsbDeviceConnection c = cnx; cnx = null; sortie = null;
        if (c != null) { try { if (itf != null) c.releaseInterface(itf); c.close(); } catch (RuntimeException ignore) { } }
    }
}
