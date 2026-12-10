# QuickBite — Campus Canteen Ordering & Queue Management System

**QuickBite** is a full-stack Android & Node.js campus food-ordering platform designed to eliminate long canteen queues. It connects **students** with **campus canteen owners** through real-time order tracking, scheduled break-time pickups, Razorpay checkout, QR/barcode pickup verification, and **MunchMate** — an AI-powered canteen assistant built on Google Gemini.

---

## Key Features

### For Students
- **Multi-Canteen & Block Discovery**: Browse canteens across campus blocks, view live menu availability, ratings, reviews, and item details.
- **Smart Cart & Checkout**: Add items to cart, choose **Dine-In** or **Takeaway** (with conditional packaging handling), and pay seamlessly via **Razorpay**.
- **Break-Time Pickup Scheduling**: Schedule orders for upcoming class breaks using the built-in break clock & pickup time picker.
- **Real-Time Order Tracking**: Live order lifecycle updates (`Pending` → `Accepted` → `Preparing` → `Ready` → `Completed`) powered by WebSockets & Firebase Cloud Messaging (FCM).
- **Digital Pickup Pass (QR & Barcode)**: Auto-generated QR codes and barcodes for fast, contactless counter verification.
- **MunchMate AI Assistant**: Streaming Gemini-powered assistant with context awareness, order tracking queries, personalized greetings, food recommendations, and conversational memory.
- **Favorites, Reviews & Suggestions**: Save favorite dishes, read/write food reviews, and suggest new menu items directly to canteen owners.
- **Offline Support**: Local Room database caching for menus and order state when connectivity drops.

### For Canteen Owners
- **Live Order Management**: Accept, prepare, and complete incoming student orders in real time with instant socket & push notifications.
- **QR & Barcode Scanner**: Built-in CameraX + ML Kit scanner to verify and fulfill student pickup passes at the counter.
- **Menu & Inventory Control**: Add, edit, and toggle item availability and stock levels on the fly.
- **Analytics & Customer Insights**: Track daily orders, customer lists, product suggestions, and student reviews.
- **Canteen Allocation & Profile Settings**: Manage canteen operations, notifications, and store profile.

### Backend & Admin
- **REST API & Real-Time Gateway**: Express.js server with Socket.IO / WebSockets (with Redis adapter support) for sub-second status sync.
- **Authentication & Security**: JWT authentication, Google Sign-In / Credential Manager, Firebase Auth & App Check, OTP email verification via Nodemailer, Helmet headers, and smart rate limiting.
- **Media & Storage**: Cloudinary integration for food and canteen imagery.
- **Web Admin Portal**: Built-in admin dashboard served from the backend for oversight.

---

## Tech Stack

### Android App (`app/`)
| Layer | Technologies |
| :--- | :--- |
| **Language & UI** | Kotlin 2.2, Jetpack Compose (Material 3), Navigation Compose |
| **Architecture** | MVVM, StateFlow / Coroutines |
| **Networking** | Retrofit 2, OkHttp, Moshi, WebSockets |
| **Local Persistence** | Room Database, SessionManager |
| **Firebase Services** | Firebase Auth, Firestore, Cloud Messaging (FCM), Storage, App Check |
| **Payments** | Razorpay Android Checkout SDK |
| **Camera & Scanning** | CameraX, Google ML Kit Barcode Scanning, ZXing |
| **Image Loading** | Coil Compose |
| **Testing** | JUnit, Robolectric, Roborazzi (screenshot tests), Compose UI Test |

### Backend Server (`server/`)
| Layer | Technologies |
| :--- | :--- |
| **Runtime & Framework** | Node.js, Express.js |
| **Database** | MongoDB Atlas (Mongoose ODM) |
| **Real-Time** | Socket.IO, `ws`, `@socket.io/redis-adapter` + Redis |
| **AI Integration** | Google Gemini API (streaming responses, intent routing, tool calling & memory) |
| **Payments** | Razorpay Node SDK |
| **Media & QR/Barcode** | Cloudinary, Multer, `qrcode`, `bwip-js` |
| **Auth & Security** | JSON Web Tokens (`jsonwebtoken`), `bcryptjs`, `helmet`, `express-rate-limit`, Nodemailer |

---

## Project Structure

```text
Quickbite/
├── app/                          # Native Android app (Kotlin + Jetpack Compose)
│   └── src/main/java/com/kadalisantosh/quickbite/
│       ├── data/                 # API clients, repositories, Room DB, Firebase & session
│       ├── ui/
│       │   ├── components/       # Reusable Compose UI components & sheets
│       │   ├── navigation/       # Navigation graph & destinations
│       │   ├── screens/          # Student, Owner, Auth & MunchMate AI screens
│       │   ├── state/            # App state models
│       │   ├── theme/            # Material 3 colors, typography & theme
│       │   └── viewmodel/        # ViewModels (Auth, Orders, Owner, AI, Items)
│       └── util/                 # Barcode, Razorpay bridge, notifications & network utils
├── server/                       # Node.js + Express backend & WebSocket server
│   ├── public/                   # Admin portal & static policy pages
│   ├── src/
│   │   ├── config/               # MongoDB & Cloudinary configuration
│   │   ├── controllers/          # AI & request controllers
│   │   ├── models/               # Mongoose schemas (User, Owner, Canteen, Item, Order, AiMemory, etc.)
│   │   ├── routes/               # REST API routes (auth, orders, items, payments, ai, etc.)
│   │   └── services/             # Gemini AI, Socket.IO, FCM, QR/Barcode, Email services
│   └── test/                     # API, queue, payment, and MunchMate E2E tests
├── gradle/                       # Gradle version catalog (libs.versions.toml)
└── .env.example                  # Environment variable template
```

---

## Getting Started

### Prerequisites
- **Android Studio** (supporting Kotlin 2.2 / AGP 9.1+ and Android SDK 36, minSdk 26)
- **Node.js** (v18+ recommended)
- **MongoDB Atlas** cluster, **Firebase** project (`google-services.json`), **Cloudinary**, **Razorpay**, and **Google Gemini API** keys

### 1. Configure Environment Variables
Copy `.env.example` to `.env` in the project root and fill in your credentials:
```bash
cp .env.example .env
```
Required variables include `MONGODB_URI`, `MONGODB_DB_NAME`, `JWT_SECRET`, `EMAIL_USER`, `EMAIL_APP_PASSWORD`, `ADMIN_SECRET`, `CLOUDINARY_*`, `GEMINI_API_KEY`, `GEMINI_MODEL`, and `RAZORPAY_KEY_*`.

### 2. Run the Backend Server
```bash
cd server
npm install
npm run dev
```
The server starts on `http://0.0.0.0:5000` with health checks at `/health` and `/api/health`.

### 3. Build & Run the Android App
1. Place your `google-services.json` inside `app/`.
2. Open the project in Android Studio and sync Gradle.
3. Run the `app` configuration on an emulator or physical Android device.

---

## License

This project is developed as a campus canteen ordering and queue management platform.
