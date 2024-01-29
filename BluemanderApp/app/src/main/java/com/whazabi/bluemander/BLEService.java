package com.whazabi.bluemander;

import android.annotation.SuppressLint;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;

import java.util.List;
import java.util.UUID;

import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.content.Intent;

import androidx.annotation.NonNull;

public class BLEService extends Service {

    private final static String TAG = BLEService.class.getSimpleName();
    private BluetoothManager m_btManager;
    private BluetoothAdapter m_btAdapter;
    private String m_btDeviceAddress;
    private BluetoothGatt m_btGatt;
    private int m_connectionState = STATE_DISCONNECTED;


    private static final int STATE_DISCONNECTED = 0;
    private static final int STATE_CONNECTING = 1;
    private static final int STATE_CONNECTED = 2;

    public final static String ACTION_GATT_CONNECTED =
            "com.example.bluetooth.le.ACTION_GATT_CONNECTED";
    public final static String ACTION_GATT_DISCONNECTED =
            "com.example.bluetooth.le.ACTION_GATT_DISCONNECTED";
    public final static String ACTION_GATT_SERVICES_DISCOVERED =
            "com.example.bluetooth.le.ACTION_GATT_SERVICES_DISCOVERED";
    public final static String ACTION_DATA_AVAILABLE =
            "com.example.bluetooth.le.ACTION_DATA_AVAILABLE";
    public final static String ACTION_DATA_SEND =
            "com.example.bluetooth.le.ACTION_DATA_SEND";
    public final static String EXTRA_DATA =
            "com.example.bluetooth.le.EXTRA_DATA";

    private final BluetoothGattCallback m_gattCallback = new BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            String intentAction;
            switch (newState) {
                case BluetoothProfile.STATE_CONNECTED:
                    intentAction = ACTION_GATT_CONNECTED;
                    m_connectionState = STATE_CONNECTED;
                    broadcastUpdate(intentAction);
                    Log.i(TAG, "Connected to Bluemander");
                    Log.i(TAG, "Attempting to start service discovery:" + m_btGatt.discoverServices());
                    break;
                case BluetoothProfile.STATE_DISCONNECTED:
                    intentAction = ACTION_GATT_DISCONNECTED;
                    m_connectionState = STATE_DISCONNECTED;
                    Log.i(TAG, "Disconnected from Bluemander");
                    broadcastUpdate(intentAction);
                    break;
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                broadcastUpdate(ACTION_GATT_SERVICES_DISCOVERED);
            } else {
                Log.w(TAG, "onServicesDiscovered() received status: " + status);
            }
        }

        @Override
        public void onCharacteristicRead(@NonNull BluetoothGatt gatt, @NonNull BluetoothGattCharacteristic characteristic, @NonNull byte[] value, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                broadcastUpdate(ACTION_DATA_AVAILABLE, characteristic, value);
            }
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "sent battery level successfully");
            } else {
                Log.d(TAG, "sent battery level was not successfull");
            }
        }

        @Override
        public void onCharacteristicChanged(@NonNull BluetoothGatt gatt, @NonNull BluetoothGattCharacteristic characteristic, @NonNull byte[] value) {
            broadcastUpdate(ACTION_DATA_AVAILABLE, characteristic, value);
        }
    };

    private void broadcastUpdate(final String action) {
        final Intent intent = new Intent(action);
        sendBroadcast(intent);
    }

    private void broadcastUpdate(final String action, final BluetoothGattCharacteristic characteristic, @NonNull byte[] value) {
        final Intent intent = new Intent(action);
        if (BluemanderAttributes.BATTERY_LEVEL.equals(characteristic.getUuid().toString())) {
            int flag = characteristic.getProperties();
            int format = BluetoothGattCharacteristic.FORMAT_UINT8;
            if (value != null && value.length > 0) {
                final int batLevel = (int) value[0];
                Log.d(TAG, "Received battery level: " + batLevel);
                intent.putExtra(EXTRA_DATA, String.valueOf(batLevel));
            }
        } else {
            if (value != null && value.length > 0) {
                final StringBuilder stringBuilder = new StringBuilder(value.length);
                Log.d(TAG, "Received data: " + (int)value[0]);
                for (byte byteChar : value) {
                    stringBuilder.append(String.format("%02X", byteChar));
                }
                intent.putExtra(EXTRA_DATA, new String(value) + "\n" + stringBuilder.toString());
            }
        }
        sendBroadcast(intent);
    }

    public class LocalBinder extends Binder {
        BLEService getService() {
            return BLEService.this;
        }
    }

    private final IBinder m_binder = new LocalBinder();

    public IBinder onBind(Intent intent) {
        return m_binder;
    }

    public boolean onUnbind(Intent intent) {
        close();
        return BLEService.super.onUnbind(intent);
    }

    public boolean initialize() {
        if (m_btManager == null) {
            m_btManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
            if (m_btManager == null) {
                Log.e(TAG, "Unable to initialize Bluetoothmanager");
                return false;
            }
        }

        m_btAdapter = m_btManager.getAdapter();
        if (m_btAdapter == null) {
            Log.e(TAG, "Unable to obtain a Bluetoothadapter");
            return false;
        }

        return true;
    }

    @SuppressLint("MissingPermission")
    public boolean connect(final String address) {
        if (m_btAdapter == null || address == null) {
            Log.w(TAG, "Bluetoothadapter not initialized or unspecified address");
            return false;
        }

        if (m_btDeviceAddress != null && address.equals(m_btDeviceAddress) && m_btGatt != null) {
            Log.d(TAG, "Trying to use an existing m_btGatt for connection");
            if (m_btGatt.connect()) {
                m_connectionState = STATE_CONNECTING;
                return true;
            } else {
                return false;
            }
        }

        final BluetoothDevice device = m_btAdapter.getRemoteDevice(address);
        if (device == null) {
            Log.w(TAG, "Device not found. Unable to connect");
            return false;
        }
        m_btGatt = device.connectGatt(this, true, m_gattCallback);
        Log.d(TAG, "trying to create a new connection");
        m_btDeviceAddress = address;
        m_connectionState = STATE_CONNECTING;
        return true;
    }

    @SuppressLint("MissingPermission")
    public void disconnect() {
        if (m_btAdapter == null || m_btGatt == null) {
            Log.w(TAG, "Bluetoothadapter not initialized");
            return;
        }
        m_btGatt.disconnect();
    }

    @SuppressLint("MissingPermission")
    public void close() {
        if (m_btGatt == null) {
            return;
        }
        m_btGatt.close();
        m_btGatt = null;
    }

    @SuppressLint("MissingPermission")
    public void readCharacteristic(BluetoothGattCharacteristic characteristic) {
        if (m_btAdapter == null || m_btGatt == null) {
            Log.w(TAG, "Bluetoothadapter not initialized");
            return;
        }
        m_btGatt.readCharacteristic(characteristic);
    }

    @SuppressLint("MissingPermission")
    public void writeCharacteristic(BluetoothGattCharacteristic characteristic, byte[] data, int type) {
        Log.d(TAG, "Writing characteristic: " + characteristic.getUuid() + " value: " + data[0]);
        if (m_btAdapter == null || m_btGatt == null) {
            Log.w(TAG, "Bluetoothadapter not initialized");
            return;
        }
        if (characteristic == null || data == null) {
            Log.w(TAG, "Characteristic or data empty");
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Log.d(TAG, "writeCharacteristic returned: " + m_btGatt.writeCharacteristic(characteristic, data, type));
        }
    }


    public List<BluetoothGattService> getSupportedGattServices() {
        if (m_btGatt == null) return null;
        return m_btGatt.getServices();
    }

    public BluetoothGattService getBluemanderService() {
        if (m_btGatt == null) return null;
        return m_btGatt.getService(UUID.fromString(BluemanderAttributes.BLUEMANDER_SERVICE));
    }

    public BluetoothGattCharacteristic getBatLevelCharacteristic() {
        if (m_btGatt == null) return null;
        return getBluemanderService().getCharacteristic(UUID.fromString(BluemanderAttributes.BATTERY_LEVEL));
    }

};
