/*
 *
 * Copyright (C) 2013 Alfonso Vinti <me@alfonsovinti.it>
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */

package it.alfonsovinti.cordova.plugins.bixolonprint;

import java.util.Map;
import java.util.HashMap;
//import java.util.Queue;
import java.util.Set;

import org.apache.cordova.CordovaInterface;
import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaWebView;
import org.apache.cordova.PluginResult;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

//import com.bixolon.printer.BixolonPrinter;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.bixolon.commonlib.BXLCommonConst;
import com.bixolon.commonlib.common.BXLFileHelper;
import com.bixolon.commonlib.downloader.XDownloader;
import com.bixolon.commonlib.log.LogService;
import com.bixolon.labelprinter.BixolonLabelPrinter;
public class BixolonPrint extends CordovaPlugin {

    private static final String TAG = "BixolonPrint";

    // Action to execute
    public static final String ACTION_PRINT_TEXT = "printText";
    public static final String ACTION_PRINT_CONNECT = "connect";
    public static final String ACTION_PRINT_1D_BARCODE = "printBarCode";
    public static final String ACTION_PRINT_QRCODE = "printQRCode";
    public static final String ACTION_GET_STATUS = "getStatus";
    public static final String ACTION_CUT_PAPER = "cutPaper";
    public static final String ACTION_START_MSR_READER_LISTENER = "startMsrReaderListener";
    public static final String ACTION_STOP_MSR_READER_LISTENER = "stopMsrReaderListener";
    public static final String ACTION_START_CONNECTION_LISTENER = "startConnectionListener";
    public static final String ACTION_RECONNECT = "reconnect";
    public static final String ACTION_DISCONNECT = "disconnect";
    public static final String ACTION_STOP_CONNECTION_LISTENER = "stopConnectionListener";
    public static final String ACTION_PRINT_DRAW = "drawText";
    // Alignment string
    public static final String ALIGNMENT_LEFT = "LEFT";
    public static final String ALIGNMENT_CENTER = "CENTER";
    public static final String ALIGNMENT_RIGHT = "RIGHT";

    // Font string
    public static final String FONT_A = "A";
    public static final String FONT_B = "B";

    @SuppressWarnings({"serial", "unused"})
    private final static Map<String, String> PRODUCT_IDS = new HashMap<String, String>() {{
        put("10", "SPP-R200");
        put("18", "SPP-100");
        put("22", "SRP-F310");
        put("31", "SRP-350II");
        put("29", "SRP-350plusII");
        put("35", "SRP-F312");
        put("36", "SRP-350IIK");
        put("40", "SPP-R200II");
        put("33", "SPP-R300");
        put("41", "SPP-R400");
    }};

    @SuppressWarnings("serial")
    private final static Map<String, Integer> MAX_COL = new HashMap<String, Integer>() {{
        put("SPP-R200", 0);
        put("SPP-100", 0);
        put("SRP-F310", 0);
        put("SRP-350II", 0);
        put("SRP-350plusII", 0);
        put("SRP-F312", 0);
        put("SRP-350IIK", 0);
        put("SPP-R200II", 0);
        put("SPP-R300", 48);
        put("SPP-R400", 69);
    }};


    public static final int STATUS_STEP_GET_STATUS = 0;
    public static final int STATUS_STEP_GET_BATTERY_STATUS = 1;
    public static final int STATUS_STEP_GET_PRINTER_ID_FIRMWARE_VERSION = 2;
    public static final int STATUS_STEP_GET_PRINTER_ID_MANUFACTURER = 3;
    public static final int STATUS_STEP_GET_PRINTER_ID_PRINTER_MODEL = 4;
    public static final int STATUS_STEP_GET_PRINTER_ID_CODE_PAGE = 5;
    public static final int STATUS_STEP_GET_PRINTER_ID_MODEL_ID = 6;
    public static final int STATUS_STEP_GET_PRINTER_ID_PRODUCT_SERIAL = 7;
    public static final int STATUS_STEP_GET_PRINTER_ID_TYPE_ID = 8;
    public static final int STATUS_STEP_COMPLETE = 10;

    //
    private CallbackContext cbContext;
    private String lastActionName;
    private JSONArray lastActionArgs;
    private String actionSuccess;
    private String actionError;
    //private Queue<Integer> printerQueue;

    public boolean isValidAction;
    public boolean optAutoConnect;
    public boolean optToastMessage;

    private int statusStep = 0;

    public String mConnectedDeviceName;
    public String mConnectedDeviceAddress;
    private JSONObject mConnectedDeviceStatus;
    public boolean mIsConnected;

    // MSR Reader
    private CallbackContext msrReaderCallbackContext;
    private CallbackContext connectionListenerCallbackContext;
    static BixolonLabelPrinter mBixolonLabelPrinter;
    @Override
    public void initialize(CordovaInterface cordova, CordovaWebView webView) {
        Log.d(TAG, "BixolonPrint.initialize_START");

        super.initialize(cordova, webView);

        // mBixolonPrinter = new BixolonPrinter(cordova.getActivity(), mHandler, null);
        mBixolonLabelPrinter = new BixolonLabelPrinter(cordova.getActivity(), mHandler, null);

        this.mIsConnected = false;
        this.mConnectedDeviceName = null;
        this.mConnectedDeviceAddress = null;
        this.mConnectedDeviceStatus = null;

        this.actionSuccess = null;
        this.actionError = null;
        this.lastActionArgs = null;
        this.lastActionName = null;

        Log.d(TAG, "BixolonPrint.initialize_END");
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "BixolonPrint.onDestroy_START");

        super.onDestroy();

        this.isValidAction = false;
        //BixolonLabelPrinter.disconnect();

        Log.d(TAG, "BixolonPrint.onDestroy_END");
    }

    /**
     * Executes the request and returns PluginResult
     *
     * @param action          Action to execute
     * @param args            JSONArray of arguments to the plugin
     * @param callbackContext The callback context used when calling back into JavaScript.
     * @return A PluginRequest object with a status
     */
    @Override
    public boolean execute(String action, JSONArray args, final CallbackContext callbackContext) throws JSONException {
        Log.d(TAG, "BixolonPrint.execute_START");

        this.isValidAction = true;
        this.cbContext = callbackContext;
        this.lastActionName = action;
        this.lastActionArgs = args;
        boolean isConnected = mBixolonLabelPrinter.isConnected();
        Log.i(TAG, "action: " + action);

       if (ACTION_PRINT_TEXT.equals(action)) {
           if (isConnected) {
               this.cbContext.success("Device is connected !");
//               mBixolonLabelPrinter.print(1, 1);
//               mBixolonLabelPrinter.endTransactionPrint();
               Log.i(TAG, "BixolonPrint - Done");
           }else{
               this.cbContext.error("Printer failed!");
           }
        } else if (ACTION_PRINT_DRAW.equals(action)) {
           JSONObject printConfig = args.optJSONObject(0);
           String customer_name = printConfig.getString("customer_name");
           String customer_phone = printConfig.getString("customer_phone");
           String merchant = printConfig.getString("merchant");
           String contact = printConfig.getString("contact");
           String address = printConfig.getString("address");
           String order_id = printConfig.getString("order_id");
           String date = printConfig.getString("date");
           if (isConnected) {
               mBixolonLabelPrinter.setAutoCutter(true, 1);
               mBixolonLabelPrinter.drawText("  ", 0, 1200, BixolonLabelPrinter.FONT_SIZE_15, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, true, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  "+merchant, 50, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, true, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Customer: "+customer_name, 100, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, true, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawQrCode("  "+order_id, 50, 300, BixolonLabelPrinter.QR_CODE_MODEL2, BixolonLabelPrinter.ECC_LEVEL_15, 8, BixolonLabelPrinter.ROTATION_270_DEGREES);

               //mBixolonLabelPrinter.drawText("", 160, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
              // mBixolonLabelPrinter.drawText("", 160, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);

               //mBixolonLabelPrinter.drawText("", 160, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
              // mBixolonLabelPrinter.drawText("", 190, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Order Number:       "+order_id, 190, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Order Date:         "+date, 240, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);

               // mBixolonLabelPrinter.draw1dBarcode(order_id, 160, 850, BixolonLabelPrinter.BARCODE_CODE128, 2, 10, 60, BixolonLabelPrinter.ROTATION_270_DEGREES, BixolonLabelPrinter.HRI_NOT_PRINTED, 0);
               mBixolonLabelPrinter.drawText("  Customer Cellphone: "+customer_phone, 290, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Merchant:           "+merchant, 350, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Merchant Contact:   "+contact, 400, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  From:", 450, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, true, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  "+address, 500, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);

               mBixolonLabelPrinter.drawText("  To:", 550, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, true, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  "+customer_name+" - "+customer_phone, 600, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Sign: ____________________________", 650, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Date: ____________________________", 700, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               mBixolonLabelPrinter.drawText("  Time: ____________________________", 750, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
               //mBixolonLabelPrinter.drawText(order_id, 360, 1200, BixolonLabelPrinter.FONT_SIZE_12, 1, 1, 0, BixolonLabelPrinter.ROTATION_270_DEGREES, false, false, BixolonLabelPrinter.TEXT_ALIGNMENT_NONE);
              // mBixolonLabelPrinter.drawQrCode(order_id, 580, 700, BixolonLabelPrinter.QR_CODE_MODEL2, BixolonLabelPrinter.ECC_LEVEL_15, 8, BixolonLabelPrinter.ROTATION_270_DEGREES);


               mBixolonLabelPrinter.print(1, 1);
               mBixolonLabelPrinter.endTransactionPrint();

           }else{
               this.cbContext.error("Printer failed!");
           }

       } else if (ACTION_PRINT_1D_BARCODE.equals(action)) {
            JSONObject printConfig = args.optJSONObject(1);
            this.optAutoConnect = printConfig.optBoolean("autoConnect");
            this.optToastMessage = printConfig.optBoolean("toastMessage");
        } else if (ACTION_PRINT_QRCODE.equals(action)) {
            JSONObject printConfig = args.optJSONObject(1);
            this.optAutoConnect = printConfig.optBoolean("autoConnect");
            this.optToastMessage = printConfig.optBoolean("toastMessage");
        } else if (ACTION_CUT_PAPER.equals(action)) {
            JSONObject printConfig = args.optJSONObject(0);
            this.optAutoConnect = printConfig.optBoolean("autoConnect");
            this.optToastMessage = printConfig.optBoolean("toastMessage");
        } else if (ACTION_GET_STATUS.equals(action)) {
            JSONObject printConfig = args.optJSONObject(1);
            this.optAutoConnect = printConfig.optBoolean("autoConnect");
            this.optToastMessage = printConfig.optBoolean("toastMessage");
        } else if (ACTION_START_MSR_READER_LISTENER.equals(action)) {
            this.optAutoConnect = true;

        } else if (ACTION_STOP_MSR_READER_LISTENER.equals(action)) {
            this.optAutoConnect = true;

        } else if (ACTION_RECONNECT.equals(action)) {
           JSONObject printConfig = args.optJSONObject(0);
           String ip_address = printConfig.getString("ip_address");
           int port_number = Integer.parseInt(printConfig.getString("port"));
           mBixolonLabelPrinter.connect(ip_address, port_number, 5000);

           isConnected = mBixolonLabelPrinter.isConnected();
           if (isConnected) {
               Log.i(TAG, "Device is connected !");
               this.cbContext.success("Device is connected !");

           }
           this.optAutoConnect = true;
        } else if (ACTION_DISCONNECT.equals(action)) {

            return true;
        } else if (ACTION_START_CONNECTION_LISTENER.equals(action)) {
            this.optAutoConnect = true;

        } else if (ACTION_STOP_CONNECTION_LISTENER.equals(action)) {
            this.optAutoConnect = true;

        } else {
            this.isValidAction = false;
            this.cbContext.error("Invalid Action");
            Log.d(TAG, "Invalid action : " + action
                    + " passed");
        }


        Log.i("BixolonPrint isConnected", String.valueOf(isConnected));

        if (isConnected) {
            Log.i(TAG, "Device is connected !");
            this.cbContext.success("Device is connected !");

        }else{
            //mBixolonLabelPrinter.findNetworkPrinters(3);
            this.cbContext.error("No printer");
            Toast.makeText(cordova.getActivity().getApplicationContext(), "Printer not connected", Toast.LENGTH_SHORT).show();
            // mBixolonLabelPrinter.connect("10.0.0.10", 9100, 5000);
        }

        //
        Log.d(TAG, "BixolonPrint.execute_END");
        return this.isValidAction;
    }

    /**
     *
     */

    @SuppressLint("HandlerLeak")
    private final Handler mHandler = new Handler()
    {
        @Override
        public void handleMessage(Message msg)
        {
            switch (msg.what)
            {

                case BixolonLabelPrinter.MESSAGE_NETWORK_DEVICE_SET:
                    if(msg.obj == null)
                    {
                        Toast.makeText(cordova.getActivity().getApplicationContext(), "No connectable device", Toast.LENGTH_SHORT).show();
                    }
                    //DialogManager.showNetworkDialog(cordova.getActivity(), msg.obj.toString());
                    break;
            }
        }
    };
    private int convert203To300DPI(int value) {
        if (mBixolonLabelPrinter.getPrinterDpi() == 2) return value;
        else return (int) (((float) value / 203.0f) * 300);
    }

}
