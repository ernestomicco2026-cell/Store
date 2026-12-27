// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Parcel;

import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 0.4.7: legge la marcia e la velocità per «Installa questa versione» (solo ad auto ferma in P). Codice nostro, sulla
 * stessa strada dei launcher MG4 (CarProps della SWI69, VehicleClient della SWI68):
 * <ul>
 *   <li>CarService di Android (android.car, via reflection): CURRENT_GEAR / GEAR_SELECTION (4 = P) e
 *       PERF_VEHICLE_SPEED; i permessi CAR_POWERTRAIN e CAR_SPEED lo Store se li concede da solo (firma platform);</li>
 *   <li>servizio del veicolo SAIC (com.saicmotor.service.vehicle): sottoservizio "vehiclecondition", marcia (codice
 *       5, 1 = P) e velocità (codice 3).</li>
 * </ul>
 * Da un thread di lavoro: aspetta al massimo qualche secondo e poi decide con {@link MarciaRegole}.
 */
final class Marcia {
    static final int CURRENT_GEAR = 289408001, GEAR_SELECTION = 289408000, PERF_VEHICLE_SPEED = 291504647;
    private static final String SAIC_PKG = "com.saicmotor.service.vehicle";
    private static final String SAIC_ACTION = "com.saicmotor.service.vehicle.VehicleService";
    private static final String HUB = "com.saicmotor.sdk.vehiclesettings.IHubService";
    private static final String COND = "com.saicmotor.sdk.vehiclesettings.IVehicleConditionService";
    private static final int HUB_GET_SERVICE = 1, COND_SPEED = 3, COND_GEAR = 5;

    private Marcia() {
    }

    /** Esito della lettura: stato (MarciaRegole) e una riga per il log. */
    static final class Lettura {
        final int stato;
        final String dettaglio;

        Lettura(int stato, String dettaglio) {
            this.stato = stato;
            this.dettaglio = dettaglio;
        }
    }

    static Lettura leggi(Context c) {
        Context app = c.getApplicationContext();
        int car = MarciaRegole.ASSENTE, saic = MarciaRegole.ASSENTE;
        float speed = Float.NaN;
        String fonte = "";
        try {
            int[] g = new int[]{MarciaRegole.ASSENTE};
            float[] v = new float[]{Float.NaN};
            if (carService(app, g, v)) {
                car = g[0];
                speed = v[0];
                fonte = "CarService";
            }
        } catch (Throwable ignored) {
        }
        if (car == MarciaRegole.ASSENTE) {
            try {
                int[] g = new int[]{MarciaRegole.ASSENTE};
                float[] v = new float[]{Float.NaN};
                if (saicService(app, g, v)) {
                    saic = g[0];
                    if (Float.isNaN(speed)) speed = v[0];
                    fonte = "servizio veicolo";
                }
            } catch (Throwable ignored) {
            }
        }
        int st = MarciaRegole.decidi(car, saic, speed);
        String d = MarciaRegole.nome(st) + (fonte.isEmpty() ? "" : " (" + fonte + ": marcia "
                + (car != MarciaRegole.ASSENTE ? car : saic) + (Float.isNaN(speed) ? "" : ", " + Math.round(speed) + " km/h") + ")");
        return new Lettura(st, d);
    }

    private static void concedi(Context c, String perm) {
        if (c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return;
        try {
            PackageManager pm = c.getPackageManager();
            pm.getClass().getMethod("grantRuntimePermission", String.class, String.class, android.os.UserHandle.class)
                    .invoke(pm, c.getPackageName(), perm, android.os.Process.myUserHandle());
        } catch (Throwable ignored) {
        }
    }

    /** CarService: true se la marcia si legge. */
    private static boolean carService(Context c, int[] gear, float[] speed) throws Exception {
        Class<?> carCls;
        try {
            carCls = Class.forName("android.car.Car");
        } catch (ClassNotFoundException e) {
            return false;
        }
        concedi(c, "android.car.permission.CAR_POWERTRAIN");
        concedi(c, "android.car.permission.CAR_SPEED");
        final CountDownLatch ok = new CountDownLatch(1);
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName n, IBinder b) {
                ok.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName n) {
            }
        };
        Object car = carCls.getMethod("createCar", Context.class, ServiceConnection.class).invoke(null, c, conn);
        try {
            carCls.getMethod("connect").invoke(car);
            if (!ok.await(3, TimeUnit.SECONDS)) return false;
            Object pm = carCls.getMethod("getCarManager", String.class).invoke(car, "property");
            if (pm == null) return false;
            Method gi = pm.getClass().getMethod("getIntProperty", int.class, int.class);
            for (int prop : new int[]{CURRENT_GEAR, GEAR_SELECTION}) {
                try {
                    gear[0] = (Integer) gi.invoke(pm, prop, 0);
                    break;
                } catch (Throwable ignored) {
                }
            }
            try {
                speed[0] = (Float) pm.getClass().getMethod("getFloatProperty", int.class, int.class).invoke(pm, PERF_VEHICLE_SPEED, 0);
            } catch (Throwable ignored) {
            }
            return gear[0] != MarciaRegole.ASSENTE;
        } finally {
            try {
                carCls.getMethod("disconnect").invoke(car);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Servizio del veicolo SAIC: true se la marcia si legge. */
    private static boolean saicService(Context c, int[] gear, float[] speed) throws Exception {
        final IBinder[] hub = new IBinder[1];
        final CountDownLatch ok = new CountDownLatch(1);
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName n, IBinder b) {
                hub[0] = b;
                ok.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName n) {
            }
        };
        // solo se il servizio esiste gia' (BIND senza AUTO_CREATE: lo Store non lo fa partire)
        if (!c.bindService(new Intent(SAIC_ACTION).setPackage(SAIC_PKG), conn, 0)) {
            try {
                c.unbindService(conn);
            } catch (Throwable ignored) {
            }
            return false;
        }
        try {
            if (!ok.await(3, TimeUnit.SECONDS) || hub[0] == null) return false;
            IBinder cond = callBinder(hub[0], HUB, HUB_GET_SERVICE, "vehiclecondition");
            if (cond == null) return false;
            gear[0] = callInt(cond, COND, COND_GEAR);
            try {
                speed[0] = callFloat(cond, COND, COND_SPEED);
            } catch (Throwable ignored) {
            }
            return true;
        } finally {
            try {
                c.unbindService(conn);
            } catch (Throwable ignored) {
            }
        }
    }

    private static IBinder callBinder(IBinder b, String desc, int code, String arg) throws Exception {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(desc);
            d.writeString(arg);
            b.transact(code, d, r, 0);
            r.readException();
            return r.readStrongBinder();
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    private static int callInt(IBinder b, String desc, int code) throws Exception {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(desc);
            b.transact(code, d, r, 0);
            r.readException();
            return r.readInt();
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    private static float callFloat(IBinder b, String desc, int code) throws Exception {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(desc);
            b.transact(code, d, r, 0);
            r.readException();
            return r.readFloat();
        } finally {
            d.recycle();
            r.recycle();
        }
    }
}
