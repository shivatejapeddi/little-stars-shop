# Little Stars Shop

Native Kotlin Android MVP for selling kids dresses.

## Included

- Email/password login and signup with Firebase Authentication.
- Firestore-backed `products` catalogue with a local demo fallback.
- Cart and checkout screens built in Kotlin.
- Razorpay Standard Checkout integration.
- Firebase Cloud Function backend endpoint to create Razorpay orders.
- Firestore order saving after payment success/failure.

## Configure Firebase

1. Create a Firebase project.
2. Add an Android app with package name `com.littlestars.shop`.
3. Enable Authentication > Email/Password.
4. Enable Firestore.
5. Download the real `google-services.json` and replace `app/google-services.json`.
6. Add product documents under `products` with:
   - `name`: string
   - `description`: string
   - `size`: string
   - `pricePaise`: number

Sample product data is in `backend/firestore.sample-products.json`.

## Configure Razorpay

The app expects a server-created Razorpay order before checkout.

1. Create Razorpay API keys.
2. Deploy `backend/functions/createPaymentOrder`.
3. Add these values in `gradle.properties`:

```properties
RAZORPAY_KEY_ID=rzp_test_your_key
PAYMENT_ORDER_URL=https://your-region-your-project.cloudfunctions.net/createPaymentOrder
```

Set backend secrets before deploying functions:

```bash
firebase functions:secrets:set RAZORPAY_KEY_ID
firebase functions:secrets:set RAZORPAY_KEY_SECRET
```

## Build APK

This workspace does not currently expose Android SDK/Java/Gradle in the shell. On a machine with Android Studio or a configured Android SDK:

```bash
gradle assembleDebug
```

The debug APK will be generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

You can also open the folder in Android Studio and run **Build > Build APK(s)**.
