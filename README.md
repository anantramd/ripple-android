# Ripple Green | Android prototype

Open the extracted Ripple folder in Android Studio with SDK 34 and JDK 17. Sync and Run on two Android 10+ devices. Java compilation checked against cached Android classes. APK packaging and physical device behavior untested.

1. Join the same trusted private IPv4 Wi-Fi network. Guest isolation, VPNs or blocked UDP broadcasts can prevent discovery.
2. Choose Receive on one phone and Choose a file on the other. Pick one local file of known size.
3. When both say Touch to pair, gently bring the top edges together. Motion on both phones within three seconds triggers discovery. Motion alone cannot identify a device. If needed tap Pair manually on both screens within three seconds.
4. Compare the six digits on both screens. Cancel on mismatch. Confirm on the sender and accept on the receiver. Keep both apps visible. Check Downloads/Ripple.

UDP discovery on port 43862, then TLS transfer. Use only on trusted networks. Discovery is unauthenticated. The displayed check is a convenience and has not been security audited. An unexpected connection can interrupt pairing. Cancel and retry. No automatic hotspot, resume or background transfers.

Test small photos first, then cancellation, mismatched peers, manual pairing and a large video. Compare the received file with the original byte for byte.