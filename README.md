# ResearchHub AI

ResearchHub AI is a professional, modern research workstation built with **Java** and **JavaFX**. It integrates the top 5 AI models into one unified platform to execute concurrent research queries, analyze similarities and discrepancies, and generate aggregated consensus reports.

---

## Key Features

- **Concurrent Processing**: Input your prompt once and send it asynchronously to Gemini, OpenAI, Claude, Cohere, and Groq.
- **AI Provider Dashboard**: Track the real-time status (Paid, Free, Expired) and usage metrics of your configured models.
- **Response Aggregation**: Algorithmic & Orchestrated synthesis highlighting consensus verdicts, mutual agreements, and conflicting points.
- **Audio-to-Text**: Stream microphone audio straight to OpenAI Whisper for accent-tolerant, noise-reduced prompt dictation.
- **Dynamic File Parsing**: Drag and drop PDF, DOCX, TXT, or images directly into the chat area. The app extracts document texts and parses visual structures.
- **Secure Local Storage**: SQLite local database stores chat histories, files, and usages. Stored API keys are encrypted locally using AES-256 GCM.

---

## Prerequisites

Before building or launching the application, ensure you have the following installed on your machine:

1. **Java Development Kit (JDK)**: Version 21 or later.
   - To verify installation: `java -version`
2. **Apache Maven**: Version 3.8 or later.
   - To verify installation: `mvn -version`

---

## How to Build and Launch

Open your terminal in the project root directory (`Research_Application_using_AI/`) and run the following commands:

### 1. Compile the Project
Download dependencies (JavaFX, SQLite, Apache POI, PDFBox, GSON) and compile the source code:
```bash
mvn clean compile
```

### 2. Run the Verification Tests
Execute the JUnit 5 test suite covering cryptographic encryption, database tables, and document text extractors:
```bash
mvn test
```

### 3. Launch the Application
Run the desktop application window:
```bash
mvn javafx:run
```

---

## First Launch Experience Guide

### Step 1: Onboarding Wizard
When launching the application for the first time, you will be prompted with a setup dialog requesting your **Email Address**. This email acts as your local profile identification.
* Your email is stored locally in the SQLite database.
* The application automatically initializes a secure 256-bit AES master key (`master.key`) under your local profile directory (`~/.researchhub/`).

### Step 2: Input Your API Keys
By default, the AI status dashboard on the right shows the providers as *Unconfigured*.
1. Click the **Manage API Keys** button at the bottom of the right panel.
2. Enter your API credentials for the providers you wish to activate:
   - **Gemini** (Google API key)
   - **OpenAI** (Bearer key)
   - **Claude** (Anthropic key)
   - **Cohere** (Bearer key)
   - **Groq** (API key)
3. Designate the billing status (Paid / Free) to help track limits.
4. Click **Save and Test Keys**. The system will verify connection status using a lightweight API ping. Active providers will change status indicators to green/blue.

### Step 3: Run Your First Research Query
1. Click the **+ New Chat** button on the left sidebar.
2. Select your desired **Research Mode** in the top dropdown (e.g. *Product Review*, *Resume Review*, *General Research*).
3. Type a query in the prompt box (or drop a document/image) and hit **➤ (Send)**.
4. Watch status updates under the chat input area in real-time as queries execute in parallel. Once completed, review the unified **Final Consensus** report!

---

## Directory Structure

```
Research_Application_using_AI/
├── pom.xml                                    # Maven Dependencies & JavaFX Build configuration
├── README.md                                  # Setup and launch guide (This file)
└── src/
    ├── main/
    │   └── java/
    │       └── com/
    │           └── researchhub/
    │               ├── App.java                # Desktop App lifecycle starter
    │               ├── ui/                     # JavaFX layouts, controllers, and styling
    │               ├── chat/                   # Conversation & message data schemas
    │               ├── ai/                     # AI Providers & asynchronous HTTP engines
    │               ├── aggregation/            # Natural language consensus synthesizers
    │               ├── storage/                # SQLite local DB schema & credentials storage
    │               ├── security/               # AES Encryption helper utilities
    │               ├── audio/                  # Audio recorder & Whisper transcriber
    │               └── uploads/                # Apache PDFBox / Apache POI parser engines
    └── test/
        └── java/
            └── com/
                └── researchhub/                # JUnit verification test suite files
```

---

## Troubleshooting

- **Microphone Audio Errors**: Ensure your OS microphone permission is enabled for Java/terminal processes. If microphone input isn't supported, check your system's default audio input device configurations.
- **SQLite Database Locks**: If you get a "Database is locked" error, ensure you do not have multiple instances of ResearchHub AI running simultaneously.
- **JavaFX Startup Errors**: If you run into classloading or system module warnings, compile with `--release 21` or ensure you run through `mvn javafx:run` which configures module paths automatically.
