# kaoFlow — Crypto Signal Platform

A full-featured crypto signal platform with a **JavaFX admin dashboard** and a **Telegram bot** for paid subscribers. Integrates with Binance via WebSocket for real-time market data.

## Architecture & Java Topics Covered

| Topic | Implementation |
|---|---|
| **OOP** | Inheritance, interfaces, polymorphism across model/service/indicator layers |
| **Collections** | `TreeMap`, `HashSet`, `CopyOnWriteArrayList`, `ConcurrentHashMap` |
| **Serialization / File I/O** | Config (`Properties`), CSV export (`OpenCSV`), PDF export (`iText 8`) |
| **Threads** | `ThreadPoolManager`, `PriceMonitorThread`, `SignalAnalysisThread`, virtual threads |
| **Socket / WebSocket** | `BinanceWebSocketClient` via OkHttp WebSocket — real-time Binance feed |
| **JDBC + MySQL** | HikariCP pool, DAO layer, schema auto-migration |
| **JavaFX GUI** | FXML views, dark CSS theme, custom Canvas chart, live table binding |
| **Telegram Bot** | `TelegramLongPollingBot` — commands, alerts, admin panel via chat |

---

## Project Structure

```
src/main/java/com/kaoflow/
├── Main.java                   # JavaFX Application entry point
├── model/                      # Signal, Subscriber, SubscriptionPlan, TradingPair, Candle, Payment
├── database/                   # DAO layer — SignalDao, SubscriberDao, TradingPairDao, CandleDao, PaymentDao
├── service/                    # Business logic — SignalService, SubscriberService, SubscriptionPlanService
├── indicator/                  # RSI, MACD, BollingerBands, VolumeAnalyzer
├── interfaces/                 # Alertable, Analyzable, Exportable
├── thread/                     # ThreadPoolManager, PriceMonitorThread, SignalAnalysisThread
├── websocket/                  # BinanceWebSocketClient
├── bot/                        # KaoFlowBot (Telegram)
├── export/                     # SignalExporter (CSV + PDF)
├── ui/                         # JavaFX controllers
│   ├── MainController.java
│   ├── DashboardController.java
│   ├── SignalsController.java
│   ├── SubscribersController.java
│   ├── AnalyticsController.java
│   ├── SettingsController.java
│   ├── CreateSignalController.java
│   └── chart/CandleChartRenderer.java
└── util/                       # ConfigManager

src/main/resources/
├── fxml/                       # FXML UI layouts
├── css/dark-theme.css          # Catppuccin Mocha dark theme
├── sql/schema.sql              # Database schema (auto-applied on first run)
├── config.properties           # Default configuration
└── logback.xml                 # Logging configuration
```

---

## Prerequisites

- **Java 21+** (tested with Java 26) — [adoptium.net](https://adoptium.net/)
- **Maven 3.9+** — already available at `C:\maven\apache-maven-3.9.6` or in PATH
- **MySQL 8.0+** — running locally or remote

---

## Setup

### 1. Database

```sql
CREATE DATABASE kaoflow CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

The schema (`signals`, `subscribers`, `subscription_plans`, `trading_pairs`, `candles`, `payments`) is applied **automatically** on first run via `sql/schema.sql`.

### 2. Configuration

Edit `src/main/resources/config.properties` (or copy it to the run directory):

```properties
db.host=localhost
db.port=3306
db.name=kaoflow
db.username=root
db.password=your_password

bot.token=YOUR_BOT_TOKEN
bot.username=your_bot_username
bot.admin.ids=YOUR_TELEGRAM_ID

pairs=BTCUSDT,ETHUSDT,SOLUSDT,BNBUSDT
```

> If `bot.token` is not set, the application starts without the Telegram bot.

### 3. Run

```bat
run.bat
```

Or directly with Maven:

```bat
set PATH=C:\maven\apache-maven-3.9.6\bin;%PATH%
mvn javafx:run
```

---

## Telegram Bot Commands

| Command | Access | Description |
|---|---|---|
| `/start` | All | Register and show status |
| `/status` | Subscribers | Subscription info |
| `/signals` | Subscribers | Last 5 signals |
| `/help` | All | Command list |
| `/broadcast <msg>` | Admin | Send message to all subscribers |
| `/stats` | Admin | Platform statistics |
| `/grant <tgId> <planId>` | Admin | Grant subscription |
| `/ban <tgId>` | Admin | Ban/unban user |

---

## Build Fat JAR

```bat
set PATH=C:\maven\apache-maven-3.9.6\bin;%PATH%
mvn clean package -q
java -jar target/kaoflow-1.0.0.jar
```

> Note: JavaFX fat-jar requires the JavaFX modules at runtime. Prefer `mvn javafx:run` for development.
