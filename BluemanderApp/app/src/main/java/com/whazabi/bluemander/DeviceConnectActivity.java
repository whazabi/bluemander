package com.whazabi.bluemander;

import android.app.Activity;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ExpandableListView;
import android.widget.SimpleExpandableListAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import org.w3c.dom.Text;

import java.sql.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class DeviceConnectActivity extends AppCompatActivity {
    private Toolbar m_toolbar;
    private final static String TAG = DeviceConnectActivity.class.getSimpleName();
    public final static String EXTRAS_DEVICE_NAME = "DEVICE_NAME";
    public final static String EXTRAS_DEVICE_ADDRESS = "DEVICE_ADDRESS";

    private TextView m_connectionStatus;
    private TextView m_dataField;
    private String m_deviceName;
    private String m_deviceAddress;
    private ExpandableListView m_gattServicesList;
    private BLEService m_bleService;
    private ArrayList<ArrayList<BluetoothGattCharacteristic>> m_gattCharacteristics =
            new ArrayList<ArrayList<BluetoothGattCharacteristic>>();
    private BluetoothGattCharacteristic m_batLevelChara;
    private BluetoothGattService m_bluemanderService;
    private boolean m_connected = false;

    private final String LIST_NAME = "NAME";
    private final String LIST_UUID = "UUID";
    private final ServiceConnection m_serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            m_bleService = ((BLEService.LocalBinder)service).getService();
            if (!m_bleService.initialize()) {
                Log.e(TAG, "Unable to initialize Bluetooth service");
                finish();
            }

            m_bleService.connect(m_deviceAddress);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            m_bleService = null;
        }
    };

    private final BroadcastReceiver m_gattUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = intent.getAction();
            if (BLEService.ACTION_GATT_CONNECTED.equals(action)) {
                m_connected = true;
                updateConnectionStatus("connected");
                invalidateOptionsMenu();
            } else if (BLEService.ACTION_GATT_DISCONNECTED.equals(action)) {
                m_connected = false;
                updateConnectionStatus("disconnected");
                invalidateOptionsMenu();
                clearUI();
            } else if (BLEService.ACTION_GATT_SERVICES_DISCOVERED.equals(action)) {
                m_bluemanderService = m_bleService.getBluemanderService();
                m_batLevelChara = m_bleService.getBatLevelCharacteristic();
                displayGattServices(m_bleService.getSupportedGattServices());
            } else if (BLEService.ACTION_DATA_AVAILABLE.equals(action)) {
                displayData(intent.getStringExtra(BLEService.EXTRA_DATA));
            } else if(Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                if(m_connected)
                    updateBattery(intent);
            }
        }
    };

    private final void updateBattery(Intent intent) {
        int level = intent.getIntExtra("level", 0);
        byte[] data = new byte[1];
        data[0] = (byte)level;
        Log.d(TAG, "Current battery level " + level);
        if (m_batLevelChara == null) {
            Log.d(TAG, "BattLevel characteristic is empty");
        } else {
            m_bleService.writeCharacteristic(m_batLevelChara, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        }
    }

    private final BroadcastReceiver m_batUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int level = intent.getIntExtra("level", 0);
            byte[] data  = new byte[1];
            data[0] = (byte)level;
            Log.d(TAG, "Current battery level: " + data[0]);
            if (m_batLevelChara == null || m_bleService == null) {
                Log.d(TAG, "BattLevel characteristic is empty");
            }
            m_bleService.writeCharacteristic(m_batLevelChara, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
        }
    };

    private final ExpandableListView.OnChildClickListener servicesListClickListener =
            new ExpandableListView.OnChildClickListener() {
                @Override
                public boolean onChildClick(ExpandableListView parent, View v, int groupPosition, int childPosition, long id) {
                    if (m_gattCharacteristics != null) {
                        final BluetoothGattCharacteristic characteristic = m_gattCharacteristics.get(groupPosition).get(childPosition);
                        final int charProp = characteristic.getProperties();
                        if((charProp | BluetoothGattCharacteristic.PROPERTY_READ) >0  ) {
                            m_bleService.readCharacteristic(characteristic);
                        }
                        return true;
                    }
                    return false;
                }
            };

    private void clearUI() {
        m_gattServicesList.setAdapter((SimpleExpandableListAdapter) null);
        m_dataField.setText("--NO DATA--");
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.gatt_services_characteristics);

        final Intent intent = getIntent();
        m_deviceName = intent.getStringExtra(EXTRAS_DEVICE_NAME);
        m_deviceAddress = intent.getStringExtra(EXTRAS_DEVICE_ADDRESS);


        ((TextView)findViewById(R.id.device_address)).setText(m_deviceAddress);
        m_gattServicesList = (ExpandableListView) findViewById(R.id.gatt_services_list);
        m_gattServicesList.setOnChildClickListener(servicesListClickListener);
        m_connectionStatus = (TextView) findViewById(R.id.connection_status);
        m_dataField = (TextView) findViewById(R.id.data_value);

        m_toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(m_toolbar);
        m_toolbar.setTitle("Device: " + m_deviceName);
        Intent gattServiceIntent = new Intent(this, BLEService.class);
        bindService(gattServiceIntent, m_serviceConnection, BIND_AUTO_CREATE);



    }

    @Override
    protected void onResume() {
        super.onResume();
        if(Build.VERSION.SDK_INT >= 33) {
            getApplicationContext().registerReceiver(m_gattUpdateReceiver, makeGattUpdateIntentFilter(), RECEIVER_EXPORTED);
            //getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED), RECEIVER_EXPORTED);
        } else {
            getApplicationContext().registerReceiver(m_gattUpdateReceiver, makeGattUpdateIntentFilter());
            //getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        }
        if (m_bleService != null) {
            final boolean result = m_bleService.connect(m_deviceAddress);
            Log.d(TAG, "Connect request result=" + result);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        //unregisterReceiver(m_gattUpdateReceiver);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unbindService(m_serviceConnection);
        m_bleService = null;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.gatt_services, menu);
        if (m_connected) {
            menu.findItem(R.id.menu_connect).setVisible(false);
            menu.findItem(R.id.menu_disconnect).setVisible(true);
        } else {
            menu.findItem(R.id.menu_connect).setVisible(true);
            menu.findItem(R.id.menu_disconnect).setVisible(false);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.menu_connect) {
            m_bleService.connect(m_deviceAddress);
            return true;
        } else if (item.getItemId() == R.id.menu_disconnect) {
            m_bleService.disconnect();
            return true;
        } else if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void updateConnectionStatus(final String resourceId) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                m_connectionStatus.setText(resourceId);
            }
        });
    }

    private void displayData(String data) {
        if (data != null) {
            m_dataField.setText(data);
        }
    }

    private void displayGattServices(List<BluetoothGattService> gattServices) {
        if (gattServices == null) return;
        String uuid = null;
        String unknownServiceString = "Unknown service";
        String unknownCharString = "Unknown characteristic";
        ArrayList<HashMap<String, String>> gattServiceData = new ArrayList<HashMap<String, String>>();
        ArrayList<ArrayList<HashMap<String, String>>> gattCharData = new ArrayList<ArrayList<HashMap<String, String>>>();
        m_gattCharacteristics = new ArrayList<ArrayList<BluetoothGattCharacteristic>>();

        for (BluetoothGattService gattService : gattServices) {
            HashMap<String, String> currentServiceData = new HashMap<String, String>();
            uuid = gattService.getUuid().toString();
            currentServiceData.put(LIST_NAME, BluemanderAttributes.lookup(uuid, unknownServiceString));
            currentServiceData.put(LIST_UUID, uuid);
            gattServiceData.add(currentServiceData);

            ArrayList<HashMap<String, String>> gattCharGroupData = new ArrayList<HashMap<String, String>>();
            List<BluetoothGattCharacteristic> gattCharacteristics = gattService.getCharacteristics();
            ArrayList<BluetoothGattCharacteristic> charas = new ArrayList<BluetoothGattCharacteristic>();

            for (BluetoothGattCharacteristic gattCharacteristic : gattCharacteristics) {
                charas.add(gattCharacteristic);
                HashMap<String, String> currentCharData = new HashMap<String, String>();
                uuid = gattCharacteristic.getUuid().toString();
                currentCharData.put(LIST_NAME, BluemanderAttributes.lookup(uuid, unknownCharString));
                currentCharData.put(LIST_UUID, uuid);
                gattCharGroupData.add(currentCharData);
            }
            m_gattCharacteristics.add(charas);
            gattCharData.add(gattCharGroupData);
        }

        SimpleExpandableListAdapter gattServiceAdapter = new SimpleExpandableListAdapter(
                this, gattServiceData, android.R.layout.simple_expandable_list_item_2,
                new String[]{LIST_NAME, LIST_UUID},
                new int[]{android.R.id.text1, android.R.id.text2},
                gattCharData, android.R.layout.simple_expandable_list_item_2,
                new String[]{LIST_NAME, LIST_UUID},
                new int[]{android.R.id.text1, android.R.id.text2});
        m_gattServicesList.setAdapter(gattServiceAdapter);

    }
    private static IntentFilter makeGattUpdateIntentFilter() {
        final IntentFilter filter = new IntentFilter();
        filter.addAction(BLEService.ACTION_GATT_CONNECTED);
        filter.addAction(BLEService.ACTION_GATT_DISCONNECTED);
        filter.addAction(BLEService.ACTION_GATT_SERVICES_DISCOVERED);
        filter.addAction(BLEService.ACTION_DATA_AVAILABLE);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        return filter;
    }

}
