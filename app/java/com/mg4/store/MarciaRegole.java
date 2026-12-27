// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.7: l'auto è ferma in P? Senza Android (si prova con prove/logica/esegui.sh). Due fonti, come nei launcher: il
 * CarService di Android (CURRENT_GEAR / GEAR_SELECTION, 4 = parcheggio) e il servizio del veicolo SAIC
 * (vehiclecondition, marcia 1 = P). Con una velocità leggibile da 1 km/h in su non è mai P.
 */
final class MarciaRegole {
    static final int P = 0, NON_P = 1, SCONOSCIUTA = 2;
    static final int ASSENTE = Integer.MIN_VALUE;
    /** VehicleGear.GEAR_PARK del CarService. */
    static final int CAR_PARK = 4;
    /** Marcia P del servizio del veicolo SAIC (come VehicleClient.GEAR_P del launcher SWI68). */
    static final int SAIC_P = 1;

    private MarciaRegole() {
    }

    static int decidi(int carGear, int saicGear, float velocita) {
        if (!Float.isNaN(velocita) && Math.abs(velocita) >= 1f) return NON_P;
        if (carGear != ASSENTE) return carGear == CAR_PARK ? P : NON_P;
        if (saicGear != ASSENTE) return saicGear == SAIC_P ? P : NON_P;
        return SCONOSCIUTA;
    }

    static String nome(int stato) {
        return stato == P ? "P" : stato == NON_P ? "non in P" : "marcia non leggibile";
    }
}
