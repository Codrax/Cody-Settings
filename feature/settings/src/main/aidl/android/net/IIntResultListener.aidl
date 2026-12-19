// Same interface as Android's own (framework tethering module), so the tethering service can call us back.
package android.net;

oneway interface IIntResultListener {
    void onResult(int resultCode);
}
