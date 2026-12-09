# The bridge talks to the page through a web message listener (no @JavascriptInterface
# reflection), and AndroidX ships its own consumer rules.

# ContractJson.toJsonValue serializes generated contract DTOs via toJson() / getWire().
-keepclassmembers class app.opentodo.contract.** {
    *** toJson();
    *** getWire();
}
