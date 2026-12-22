package com.saicmotor.radio.model;

import android.content.Context;

/** Simulation : la base de la radio, une seule pour tout le processus ; ici la bande et la fréquence FM en cours. */
public class RadioStorage {
    public static int band = 1, fmChannel = -1;
    /** Base plus complète, posée par un test (FakeCar) ; null : celle-ci. */
    public static RadioStorage instance;
    private static final RadioStorage DEFAULT = new RadioStorage();
    public static RadioStorage getInstance(Context c) { return instance != null ? instance : DEFAULT; }
    public int getStoredRadioBand() { return band; }
    public int getStoredRadioChannel(int band) { return band == 1 ? fmChannel : -1; }
}
