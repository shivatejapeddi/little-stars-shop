const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const Razorpay = require("razorpay");

const RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
const RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");

exports.createPaymentOrder = onRequest({
  cors: true,
  secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
}, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "POST required" });
    return;
  }

  const amount = Number(req.body.amount);
  const currency = req.body.currency || "INR";
  const receipt = req.body.receipt || `receipt_${Date.now()}`;

  if (!Number.isInteger(amount) || amount < 100) {
    res.status(400).json({ error: "amount must be an integer in paise" });
    return;
  }

  try {
    const razorpay = new Razorpay({
      key_id: RAZORPAY_KEY_ID.value(),
      key_secret: RAZORPAY_KEY_SECRET.value()
    });
    const order = await razorpay.orders.create({
      amount,
      currency,
      receipt,
      payment_capture: 1
    });
    res.status(200).json(order);
  } catch (error) {
    res.status(500).json({ error: error.message || "Unable to create order" });
  }
});
