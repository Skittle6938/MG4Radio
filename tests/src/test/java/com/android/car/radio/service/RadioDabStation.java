package com.android.car.radio.service;

/** Simulation de la classe de la radio : station DAB+, avec le constructeur utilisé pour un code gardé (DabCodes). */
public class RadioDabStation {
    private final int pty, ensembleId, frequencyIndex, type, frequencyChannel;
    private final String serviceName, ensembleName;
    private final long serviceId;

    public RadioDabStation(int pty, String serviceName, long serviceId, String ensembleName, int ensembleId,
                           int frequencyIndex, int type, int frequencyChannel) {
        this.pty = pty; this.serviceName = serviceName; this.serviceId = serviceId; this.ensembleName = ensembleName;
        this.ensembleId = ensembleId; this.frequencyIndex = frequencyIndex; this.type = type; this.frequencyChannel = frequencyChannel;
    }

    public int getPty() { return pty; }
    public String getServiceName() { return serviceName; }
    public long getServiceId() { return serviceId; }
    public String getEnsembleName() { return ensembleName; }
    public int getEnsembleId() { return ensembleId; }
    public int getFrequencyIndex() { return frequencyIndex; }
    public int getType() { return type; }
    public int getFrequencyChannel() { return frequencyChannel; }
    @Override public String toString() { return "DAB " + serviceName + " " + Long.toHexString(serviceId); }
}
