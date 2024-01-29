package com.whazabi.bluemander;

import android.Manifest;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ListView;

import java.util.ArrayList;

import android.content.Intent;
import android.widget.TextView;
import android.widget.Toast;


public class MainActivity extends AppCompatActivity implements Toolbar.OnMenuItemClickListener {

    private BleDeviceListAdapter m_btDeviceListAdapter;
    Toolbar m_toolbar;
    ListView m_deviceList;
    private BluetoothAdapter m_btAdapter;
    private BluetoothLeScanner m_btScanner;
    private final static int REQUEST_ENABLE_BIT = 1;
    private static final int PERMISSION_REQUEST_BLUETOOTH_SCAN = 1;
    private static final int PERMISSION_REQUEST_BLUETOOTH_CONNECT = 2;

    boolean m_btScanning;
    private Handler m_handler;
    private static final int SCAN_PERIOD = 5000;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        m_toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(m_toolbar);
        m_toolbar.setOnMenuItemClickListener(this);
        m_deviceList = findViewById(R.id.device_list);
        m_deviceList.setVisibility(View.VISIBLE);
        m_deviceList.setAdapter(m_btDeviceListAdapter);
        m_deviceList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @SuppressLint("MissingPermission")
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                final BluetoothDevice device = m_btDeviceListAdapter.getDevice(position);
                if (device == null) return;
                final Intent intent = new Intent(getApplicationContext(), DeviceConnectActivity.class);
                intent.putExtra(DeviceConnectActivity.EXTRAS_DEVICE_NAME, device.getName());
                intent.putExtra(DeviceConnectActivity.EXTRAS_DEVICE_ADDRESS, device.getAddress());
                if (m_btScanning) {
                    m_btScanner.stopScan(m_btScanCallback);
                    m_btScanning = false;
                }
                startActivity(intent);
            }
        });
        m_handler = new Handler(Looper.getMainLooper());

        if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            Toast.makeText(this, "Bluetooth LE is not supported by this device", Toast.LENGTH_SHORT).show();
            finish();
        }

        final BluetoothManager btManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        m_btAdapter = btManager.getAdapter();

        if (m_btAdapter != null && !m_btAdapter.isEnabled()) {
            Intent enableIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            resultLauncher.launch(enableIntent);
        }

        assert m_btAdapter != null;
        m_btScanner = m_btAdapter.getBluetoothLeScanner();



    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater=getMenuInflater();
        inflater.inflate(R.menu.toolbar_menu, menu);
        if(!m_btScanning) {
            menu.findItem(R.id.menu_scan).setVisible(true);
            menu.findItem(R.id.menu_stop).setVisible(false);
        } else {
            menu.findItem(R.id.menu_scan).setVisible(false);
            menu.findItem(R.id.menu_stop).setVisible(true);
        }
        return true;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (item.getItemId() == R.id.menu_scan) {
            m_btDeviceListAdapter.clear();
            btScan(true);
        } else if (item.getItemId() == R.id.menu_stop) {
                btScan(false);
        }
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (m_btAdapter != null && !m_btAdapter.isEnabled()) {
            Intent enableIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            resultLauncher.launch(enableIntent);
        }
        if(this.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            final AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setTitle("This app needs Bluetooth Scan access");
            builder.setMessage("Please grant bluetooth scanning permission so this ap can scan for devices.");
            builder.setPositiveButton(android.R.string.ok, null);
            builder.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialog) {
                    requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN}, PERMISSION_REQUEST_BLUETOOTH_SCAN);
                }
            });
            builder.show();
        }
        if(this.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            final AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setTitle("This app needs Bluetooth Scan access");
            builder.setMessage("Please grant bluetooth scanning permission so this ap can scan for devices.");
            builder.setPositiveButton(android.R.string.ok, null);
            builder.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override
                public void onDismiss(DialogInterface dialog) {
                    requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, PERMISSION_REQUEST_BLUETOOTH_CONNECT);
                }
            });
            builder.show();
        }
        m_btDeviceListAdapter = new BleDeviceListAdapter();
        m_deviceList.setAdapter(m_btDeviceListAdapter);
        btScan(true);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        if (requestCode == REQUEST_ENABLE_BIT && resultCode == Activity.RESULT_CANCELED) {
            finish();
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onPause() {
        super.onPause();
        btScan(false);
        m_btDeviceListAdapter.clear();
    }

    @SuppressLint("MissingPermission")
    private void btScan(final boolean enable) {
        if (enable) {
            m_handler.postDelayed(new Runnable() {
                @SuppressLint("MissingPermission")
                @Override
                public void run() {
                    m_btScanning = false;
                    m_btScanner.stopScan(m_btScanCallback);
                    invalidateOptionsMenu();
                }
            }, SCAN_PERIOD);

            m_btScanning = true;
            m_btScanner.startScan(m_btScanCallback);
        } else {
            m_btScanning = false;
            m_btScanner.stopScan(m_btScanCallback);
        }
        invalidateOptionsMenu();
    }

    private class BleDeviceListAdapter extends BaseAdapter {
        private final ArrayList<BluetoothDevice> m_btDevices;
        private final LayoutInflater m_inflator;

        public BleDeviceListAdapter() {
            super();
            m_btDevices = new ArrayList<>();
            m_inflator = MainActivity.this.getLayoutInflater();
        }

        @SuppressLint("MissingPermission")
        public void addDevice(BluetoothDevice device) {
            if (!m_btDevices.contains(device) && device.getName() != null) {
                if (device.getName().equals("Bluemander"))
                    m_btDevices.add(device);
            }
        }

        public BluetoothDevice getDevice(int position) {
            return m_btDevices.get(position);
        }

        public void clear() {
            m_btDevices.clear();
        }

        @Override
        public int getCount() {
            return m_btDevices.size();
        }

        @Override
        public Object getItem(int position) {
            return m_btDevices.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        @SuppressLint({"MissingPermission", "InflateParams"})
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder viewHolder;
            if (convertView == null) {
                convertView = m_inflator.inflate(R.layout.listitem_device, null);
                viewHolder = new ViewHolder();
                viewHolder.deviceAddress = convertView.findViewById(R.id.device_address);
                viewHolder.deviceName = convertView.findViewById(R.id.device_name);
                convertView.setTag(viewHolder);
            } else {
                viewHolder = (ViewHolder) convertView.getTag();
            }

            BluetoothDevice device = m_btDevices.get(position);
            final String deviceName = device.getName();
            if (deviceName != null && deviceName.length() > 0) {
                viewHolder.deviceName.setText(deviceName);
            } else {
                viewHolder.deviceName.setText(R.string.unknown_device);
            }
            viewHolder.deviceAddress.setText(device.getAddress());

            return convertView;
        }

    }

    private final ScanCallback m_btScanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            super.onScanResult(callbackType, result);
            m_btDeviceListAdapter.addDevice(result.getDevice());
            m_btDeviceListAdapter.notifyDataSetChanged();
        }
    };

    static class ViewHolder {
        TextView deviceName;
        TextView deviceAddress;
    }

    ActivityResultLauncher<Intent> resultLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
            new ActivityResultCallback<ActivityResult>() {
                @Override
                public void onActivityResult(ActivityResult o) {
                    if(o.getResultCode() == Activity.RESULT_OK) {
                        Intent data = o.getData();
                        Log.d("ResultLauncher", "returned intent data: " + data);
                    }
                }
            });
}