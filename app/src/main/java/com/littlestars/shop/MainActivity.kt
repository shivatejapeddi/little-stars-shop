package com.littlestars.shop

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class Product(
    val id: String,
    val name: String,
    val description: String,
    val size: String,
    val pricePaise: Int
)

class MainActivity : Activity(), PaymentResultWithDataListener {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val cart = linkedMapOf<Product, Int>()
    private var currentProducts = sampleProducts()
    private var latestCheckoutTotal = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Checkout.preload(applicationContext)

        if (auth.currentUser == null) {
            showAuth()
        } else {
            loadProducts()
        }
    }

    private fun showAuth() {
        val email = input("Email")
        val password = input("Password").apply { inputType = 0x00000081 }
        val root = screen {
            addView(title("Little Stars"))
            addView(subtitle("Kids dresses, tiny celebrations, easy checkout."))
            addView(email)
            addView(password)
            addView(button("Login") { signIn(email.text.toString(), password.text.toString()) })
            addView(button("Create account") { register(email.text.toString(), password.text.toString()) })
            addView(secondaryButton("View demo catalogue") { loadSampleProducts() })
        }
        setContentView(root)
    }

    private fun signIn(email: String, password: String) {
        if (!validCredentials(email, password)) return
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { loadProducts() }
            .addOnFailureListener { toast(it.localizedMessage ?: "Login failed") }
    }

    private fun register(email: String, password: String) {
        if (!validCredentials(email, password)) return
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { loadProducts() }
            .addOnFailureListener { toast(it.localizedMessage ?: "Signup failed") }
    }

    private fun validCredentials(email: String, password: String): Boolean {
        if (!email.contains("@") || password.length < 6) {
            toast("Use a valid email and a password of at least 6 characters.")
            return false
        }
        return true
    }

    private fun loadProducts() {
        db.collection("products").get()
            .addOnSuccessListener { snapshot ->
                val products = snapshot.documents.mapNotNull { doc ->
                    val price = doc.getLong("pricePaise")?.toInt() ?: return@mapNotNull null
                    Product(
                        id = doc.id,
                        name = doc.getString("name") ?: "Kids dress",
                        description = doc.getString("description") ?: "",
                        size = doc.getString("size") ?: "2-8Y",
                        pricePaise = price
                    )
                }
                showProducts(products.ifEmpty { sampleProducts() })
            }
            .addOnFailureListener {
                toast("Using demo products until Firebase is configured.")
                showProducts(sampleProducts())
            }
    }

    private fun loadSampleProducts() {
        showProducts(sampleProducts())
    }

    private fun showProducts(products: List<Product>) {
        currentProducts = products
        val list = LinearLayout(this).vertical()
        products.forEach { product -> list.addView(productRow(product)) }

        val root = screen {
            addView(header("Shop", "Cart (${cart.values.sum()})", ::showCart))
            addView(sectionLabel("New kids dresses"))
            addView(list)
        }
        setContentView(root)
    }

    private fun productRow(product: Product): View {
        return card {
            addView(TextView(context).apply {
                text = "Dress"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 18f
                setBackgroundColor(Color.parseColor("#FF6B6B"))
                layoutParams = LinearLayout.LayoutParams(match, dp(92)).withMargins(0, 0, 0, dp(12))
            })
            addView(label(product.name, 18f, "#1D252C"))
            addView(label(product.description, 14f, "#53616C"))
            addView(label("Size: ${product.size}", 13f, "#6B7280"))
            addView(label("Rs ${product.pricePaise / 100}", 17f, "#247BA0"))
            addView(button("Add to cart") {
                cart[product] = (cart[product] ?: 0) + 1
                toast("${product.name} added")
                showProducts(currentProducts)
            })
        }
    }

    private fun showCart() {
        val root = screen {
            addView(header("Cart", "Back", { loadProducts() }))
            if (cart.isEmpty()) {
                addView(subtitle("Your cart is empty."))
            } else {
                cart.forEach { (product, quantity) ->
                    addView(card {
                        addView(label("${product.name} x $quantity", 17f, "#1D252C"))
                        addView(label("Rs ${(product.pricePaise * quantity) / 100}", 15f, "#247BA0"))
                    })
                }
                addView(sectionLabel("Total: Rs ${cartTotalPaise() / 100}"))
                addView(button("Pay securely") { beginCheckout() })
            }
        }
        setContentView(root)
    }

    private fun beginCheckout() {
        if (BuildConfig.RAZORPAY_KEY_ID.isBlank()) {
            toast("Add RAZORPAY_KEY_ID in gradle.properties first.")
            return
        }
        latestCheckoutTotal = cartTotalPaise()
        if (latestCheckoutTotal <= 0) return

        Thread {
            val orderId = createPaymentOrder(latestCheckoutTotal)
            runOnUiThread { openRazorpay(orderId) }
        }.start()
    }

    private fun createPaymentOrder(amountPaise: Int): String? {
        if (BuildConfig.PAYMENT_ORDER_URL.isBlank()) return null
        return try {
            val connection = URL(BuildConfig.PAYMENT_ORDER_URL).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            val payload = JSONObject()
                .put("amount", amountPaise)
                .put("currency", "INR")
                .put("receipt", "cart_${UUID.randomUUID().toString().take(10)}")
            OutputStreamWriter(connection.outputStream).use { it.write(payload.toString()) }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(response).optString("id").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun openRazorpay(orderId: String?) {
        if (orderId == null) {
            toast("Backend order URL not configured or unreachable.")
            return
        }
        val checkout = Checkout()
        checkout.setKeyID(BuildConfig.RAZORPAY_KEY_ID)
        val options = JSONObject()
            .put("name", "Little Stars")
            .put("description", "Kids dress order")
            .put("currency", "INR")
            .put("amount", latestCheckoutTotal)
            .put("order_id", orderId)
            .put("theme", JSONObject().put("color", "#247BA0"))

        auth.currentUser?.email?.let {
            options.put("prefill", JSONObject().put("email", it))
        }
        checkout.open(this, options)
    }

    override fun onPaymentSuccess(razorpayPaymentID: String?, paymentData: PaymentData?) {
        saveOrder("paid", razorpayPaymentID, paymentData?.orderId)
        cart.clear()
        toast("Payment successful")
        loadProducts()
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        saveOrder("failed", response, paymentData?.orderId)
        toast("Payment failed. Please try again.")
    }

    private fun saveOrder(status: String, paymentRef: String?, orderId: String?) {
        val user = auth.currentUser ?: return
        val items = cart.map { (product, quantity) ->
            mapOf(
                "productId" to product.id,
                "name" to product.name,
                "quantity" to quantity,
                "pricePaise" to product.pricePaise
            )
        }
        db.collection("orders").add(
            mapOf(
                "userId" to user.uid,
                "items" to items,
                "amountPaise" to latestCheckoutTotal,
                "status" to status,
                "razorpayPaymentRef" to paymentRef,
                "razorpayOrderId" to orderId,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
    }

    private fun sampleProducts() = listOf(
        Product("demo-1", "Rainbow party frock", "Soft cotton lining with bright tulle layers.", "3-7Y", 129900),
        Product("demo-2", "Floral summer dress", "Lightweight everyday dress for warm days.", "2-6Y", 89900),
        Product("demo-3", "Festive lehenga set", "Comfort fit set for birthdays and functions.", "4-9Y", 219900),
        Product("demo-4", "Denim pinafore", "Play-ready pinafore with adjustable straps.", "2-8Y", 119900)
    )

    private fun screen(content: LinearLayout.() -> Unit): ScrollView {
        val container = LinearLayout(this).vertical().apply {
            setPadding(dp(18), dp(24), dp(18), dp(32))
            setBackgroundColor(Color.parseColor("#FFF8EC"))
            content()
        }
        return ScrollView(this).apply { addView(container) }
    }

    private fun header(title: String, action: String, onAction: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title, 28f, "#1D252C"), LinearLayout.LayoutParams(0, wrap, 1f))
            addView(secondaryButton(action, onAction))
        }
    }

    private fun title(text: String) = label(text, 34f, "#1D252C")
    private fun subtitle(text: String) = label(text, 16f, "#53616C")
    private fun sectionLabel(text: String) = label(text, 20f, "#1D252C")

    private fun label(textValue: String, size: Float, color: String): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = size
            setTextColor(Color.parseColor(color))
            setPadding(0, dp(6), 0, dp(6))
        }
    }

    private fun input(hintValue: String): EditText {
        return EditText(this).apply {
            hint = hintValue
            setSingleLine(true)
            textSize = 16f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(match, wrap).withMargins(0, dp(8), 0, dp(8))
        }
    }

    private fun button(textValue: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = textValue
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.primary_button)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(match, wrap).withMargins(0, dp(8), 0, dp(8))
        }
    }

    private fun secondaryButton(textValue: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = textValue
            setTextColor(Color.parseColor("#247BA0"))
            setBackgroundResource(R.drawable.secondary_button)
            setOnClickListener { onClick() }
        }
    }

    private fun card(content: LinearLayout.() -> Unit): LinearLayout {
        return LinearLayout(this).vertical().apply {
            setBackgroundResource(R.drawable.card_bg)
            layoutParams = LinearLayout.LayoutParams(match, wrap).withMargins(0, dp(10), 0, dp(10))
            content()
        }
    }

    private fun LinearLayout.vertical(): LinearLayout {
        orientation = LinearLayout.VERTICAL
        return this
    }

    private fun LinearLayout.LayoutParams.withMargins(left: Int, top: Int, right: Int, bottom: Int): LinearLayout.LayoutParams {
        setMargins(left, top, right, bottom)
        return this
    }

    private fun cartTotalPaise() = cart.entries.sumOf { it.key.pricePaise * it.value }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private val match = LinearLayout.LayoutParams.MATCH_PARENT
    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
}
