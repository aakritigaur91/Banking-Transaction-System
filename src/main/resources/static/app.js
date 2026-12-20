"use strict";

const $ = id => document.getElementById(id);

const numberFormat = new Intl.NumberFormat("en-IN");

const currencyFormat = new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR"
});

let pendingTransaction = null;
let transactionBusy = false;
let simulationBusy = false;
let simulationTimer = null;

// ================================
// API HELPER
// ================================

async function api(url, options = {}) {
    const response = await fetch(url, {
        cache: "no-store",
        ...options
    });

    if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
    }

    return response.json();
}

function setText(id, value) {
    $(id).textContent = value;
}

function showMessage(id, message, type = "") {
    const element = $(id);
    element.textContent = message;
    element.className = `message ${type}`;
    element.hidden = false;
}

function createBadge(status) {
    const badge = document.createElement("span");
    badge.className =
        `status-badge status-${status.toLowerCase()}`;
    badge.textContent = status;
    return badge;
}

function addCell(row, value) {
    const cell = document.createElement("td");

    if (value instanceof Node) {
        cell.appendChild(value);
    } else {
        cell.textContent = value ?? "—";
    }

    row.appendChild(cell);
}

function showTableMessage(id, columns, message) {
    const body = $(id);
    body.replaceChildren();

    const row = document.createElement("tr");
    const cell = document.createElement("td");

    cell.colSpan = columns;
    cell.textContent = message;

    row.appendChild(cell);
    body.appendChild(row);
}

// ================================
// SERVER HEALTH
// ================================

async function checkHealth() {
    const badge = $("server-status");

    try {
        const data = await api("/api/health");

        badge.textContent =
            data.status === "UP" ? "Server Online" : "Server Unavailable";

        badge.className =
            data.status === "UP"
                ? "status-badge status-up"
                : "status-badge status-down";

    } catch (error) {
        badge.textContent = "Server Offline";
        badge.className = "status-badge status-down";
    }
}

// ================================
// DASHBOARD STATISTICS
// ================================

async function loadDashboard() {
    const fields = {
        "total-customers": "totalCustomers",
        "total-accounts": "totalAccounts",
        "total-transactions": "totalTransactions",
        "successful-transactions": "successfulTransactions",
        "failed-transactions": "failedTransactions",
        "rejected-transactions": "rejectedTransactions",
        "rejected-requests": "rejectedRequests"
    };

    try {
        const data = await api("/api/dashboard/stats");

        for (const [id, key] of Object.entries(fields)) {
            setText(id, numberFormat.format(data[key]));
        }

        setText(
            "total-balance",
            currencyFormat.format(data.totalBalance)
        );

    } catch (error) {
        Object.keys(fields).forEach(id =>
            setText(id, "Unavailable")
        );

        setText("total-balance", "Unavailable");
    }
}

// ================================
// ACCOUNT MANAGEMENT
// ================================

async function loadAccounts() {
    try {
        const accounts = await api("/api/accounts");
        const body = $("accounts-body");

        body.replaceChildren();

        for (const account of accounts) {
            const row = document.createElement("tr");

            addCell(row, account.accountId);
            addCell(row, account.customerId);
            addCell(row, account.customerName);
            addCell(row, currencyFormat.format(account.balance));
            addCell(row, createBadge(account.status));

            body.appendChild(row);
        }

        if (accounts.length === 0) {
            showTableMessage(
                "accounts-body", 5, "No accounts found"
            );
        }

        if (!pendingTransaction && !transactionBusy) {
            populateAccountOptions(accounts);
        }

    } catch (error) {
        showTableMessage(
            "accounts-body", 5, "Unable to load accounts"
        );
    }
}

function populateAccountOptions(accounts) {
    const selects = [
        $("source-account"),
        $("destination-account")
    ];

    for (const select of selects) {
        const previousValue = select.value;

        select.replaceChildren(
            new Option("Select account", "")
        );

        for (const account of accounts) {
            const label =
                `#${account.accountId} - ${account.customerName}`;

            const option = new Option(
                label,
                account.accountId
            );

            option.disabled = account.status !== "ACTIVE";

            select.appendChild(option);
        }

        select.value = previousValue;

        if (select.selectedOptions[0]?.disabled) {
            select.value = "";
        }
    }
}

// ================================
// TRANSACTION HISTORY
// ================================

async function loadTransactions() {
    try {
        const transactions =
            await api("/api/transactions?limit=50");

        const body = $("transactions-body");
        body.replaceChildren();

        for (const transaction of transactions) {
            const row = document.createElement("tr");

            addCell(row, transaction.transactionId);
            addCell(row, transaction.transactionType);
            addCell(row, transaction.sourceAccountId);
            addCell(row, transaction.destinationAccountId);

            addCell(
                row,
                currencyFormat.format(transaction.amount)
            );

            addCell(row, createBadge(transaction.status));

            addCell(
                row,
                transaction.createdAt
                    ? transaction.createdAt.replace("T", " ")
                    : "—"
            );

            body.appendChild(row);
        }

        if (transactions.length === 0) {
            showTableMessage(
                "transactions-body", 7, "No transactions found"
            );
        }

    } catch (error) {
        showTableMessage(
            "transactions-body",
            7,
            "Unable to load transactions"
        );
    }
}

// ================================
// TRANSACTION FORM
// ================================

function updateTransactionForm() {
    const type = $("transaction-type").value;

    const needsSource = type !== "DEPOSIT";
    const needsDestination = type !== "WITHDRAWAL";

    $("source-group").hidden = !needsSource;
    $("destination-group").hidden = !needsDestination;

    $("source-account").required = needsSource;
    $("destination-account").required = needsDestination;

    $("source-account").disabled =
        !needsSource || pendingTransaction !== null;

    $("destination-account").disabled =
        !needsDestination || pendingTransaction !== null;
}

function lockTransactionFields(locked) {
    $("transaction-type").disabled = locked;
    $("amount").disabled = locked;

    updateTransactionForm();
}

function buildTransactionRequest() {
    const type = $("transaction-type").value;
    const amount = $("amount").value.trim();

    if (
        !/^\d+(\.\d{1,2})?$/.test(amount) ||
        Number(amount) <= 0 ||
        Number(amount) > 9999999999999.99
    ) {
        throw new Error("Enter a valid positive amount.");
    }

    const source = type === "DEPOSIT"
        ? null
        : Number($("source-account").value);

    const destination = type === "WITHDRAWAL"
        ? null
        : Number($("destination-account").value);

    if (
        (source !== null &&
            (!Number.isSafeInteger(source) || source <= 0)) ||
        (destination !== null &&
            (!Number.isSafeInteger(destination) || destination <= 0))
    ) {
        throw new Error("Select the required accounts.");
    }

    if (type === "TRANSFER" && source === destination) {
        throw new Error(
            "Source and destination accounts must be different."
        );
    }

    return {
        transactionId: crypto.randomUUID(),
        transactionType: type,
        sourceAccountId: source,
        destinationAccountId: destination,
        amount: amount
    };
}

async function submitTransaction(event) {
    event.preventDefault();

    if (transactionBusy) return;

    try {
        if (!pendingTransaction) {
            pendingTransaction = buildTransactionRequest();
        }
    } catch (error) {
        showMessage(
            "transaction-message",
            error.message,
            "error"
        );
        return;
    }

    transactionBusy = true;

    $("submit-transaction").disabled = true;
    $("reset-transaction").disabled = true;

    lockTransactionFields(true);

    showMessage(
        "transaction-message",
        "Processing transaction..."
    );

    try {
        const result = await api("/api/transactions", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(pendingTransaction)
        });

        if (result.success === true) {
            showMessage(
                "transaction-message",
                `Transaction successful. ID: ${result.transactionId}`,
                "success"
            );

            pendingTransaction = null;
            $("amount").value = "";

        } else {
            showMessage(
                "transaction-message",
                `Transaction not confirmed. Check history. ID: ${
                    pendingTransaction.transactionId
                }`,
                "warning"
            );
        }

    } catch (error) {
        showMessage(
            "transaction-message",
            `Response unavailable. Retry uses the same transaction ID: ${
                pendingTransaction.transactionId
            }`,
            "warning"
        );

    } finally {
        transactionBusy = false;

        lockTransactionFields(pendingTransaction !== null);

        $("submit-transaction").disabled = false;
        $("reset-transaction").disabled = false;

        $("submit-transaction").textContent =
            pendingTransaction
                ? "Retry Same Request"
                : "Process Transaction";

        await refreshData();
    }
}

function resetTransaction() {
    if (transactionBusy) return;

    if (pendingTransaction) {
        const confirmed = confirm(
            "The previous transaction is not confirmed. " +
            "Check its status before creating a new request. Continue?"
        );

        if (!confirmed) return;
    }

    pendingTransaction = null;

    $("transaction-form").reset();
    $("transaction-message").hidden = true;

    $("submit-transaction").textContent =
        "Process Transaction";

    lockTransactionFields(false);
    loadAccounts();
}

// ================================
// MULTITHREADED SIMULATOR
// ================================

function setSimulationBusy(busy) {
    simulationBusy = busy;

    $("start-simulation").disabled = busy;
    $("workers").disabled = busy;
    $("simulation-count").disabled = busy;
}

async function startSimulation(event) {
    event.preventDefault();

    if (simulationBusy) return;

    const workers = Number($("workers").value);
    const transactions = Number($("simulation-count").value);

    if (
        ![1, 5, 10, 20].includes(workers) ||
        !Number.isInteger(transactions) ||
        transactions < 1 ||
        transactions > 50000
    ) {
        showMessage(
            "simulation-message",
            "Invalid simulation configuration.",
            "error"
        );
        return;
    }

    const confirmed = confirm(
        `Run ${transactions} transactions using ${workers} threads? ` +
        "This will modify demo account balances."
    );

    if (!confirmed) return;

    setSimulationBusy(true);

    $("simulation-results").hidden = true;

    showMessage(
        "simulation-message",
        "Starting simulation..."
    );

    try {
        await api(
            `/api/simulation/start?workers=${workers}` +
            `&transactions=${transactions}`,
            { method: "POST" }
        );

    } catch (error) {
        showMessage(
            "simulation-message",
            "Start response unavailable. Checking simulation status...",
            "warning"
        );
    }

    await pollSimulation();
}

async function pollSimulation() {
    clearTimeout(simulationTimer);

    try {
        const result = await api("/api/simulation/status");

        switch (result.status) {
            case "RUNNING":

                setSimulationBusy(true);

                $("simulation-results").hidden = true;

                showMessage(
                    "simulation-message",
                    `Simulation running: ${result.workers} threads, ` +
                    `${result.transactions} transactions. Please wait.`
                );

                simulationTimer = setTimeout(
                    pollSimulation, 1500
                );

                break;

            case "COMPLETED":

                setSimulationBusy(false);

                displaySimulationResults(result);

                showMessage(
                    "simulation-message",
                    "Simulation completed.",
                    "success"
                );

                await refreshData();

                break;

            case "FAILED":

                setSimulationBusy(false);

                showMessage(
                    "simulation-message",
                    result.message || "Simulation failed.",
                    "error"
                );

                await refreshData();

                break;

            case "IDLE":

                setSimulationBusy(false);

                showMessage(
                    "simulation-message",
                    "No active simulation."
                );

                break;
        }

    } catch (error) {
        setSimulationBusy(true);

        showMessage(
            "simulation-message",
            "Status unavailable. Reconnecting...",
            "warning"
        );

        simulationTimer = setTimeout(
            pollSimulation, 3000
        );
    }
}

function displaySimulationResults(result) {
    $("simulation-results").hidden = false;

    setText("sim-workers", result.workers);

    setText(
        "sim-total",
        numberFormat.format(result.totalTransactions)
    );

    setText(
        "sim-successful",
        numberFormat.format(result.successfulTransactions)
    );

    setText(
        "sim-unsuccessful",
        numberFormat.format(result.unsuccessfulTransactions)
    );

    setText("sim-errors", result.executionErrors);

    setText(
        "sim-duration",
        `${result.durationSeconds.toFixed(2)} s`
    );

    setText(
        "sim-throughput",
        result.throughput.toFixed(2)
    );

    setText(
        "sim-success-rate",
        `${result.successRate.toFixed(2)}%`
    );
}

// ================================
// PERFORMANCE BENCHMARK
// ================================

function loadBenchmark() {

    // Recorded results from benchmark_results.csv.
    // Each configuration processed 50,000 transactions.

    const results = [
        {
            workers: 1,
            total: 50000,
            duration: 1402.766,
            throughput: 35.64,
            successRate: 100
        },
        {
            workers: 5,
            total: 50000,
            duration: 495.070,
            throughput: 101.00,
            successRate: 100
        },
        {
            workers: 10,
            total: 50000,
            duration: 543.752,
            throughput: 91.95,
            successRate: 100
        },
        {
            workers: 20,
            total: 50000,
            duration: 495.872,
            throughput: 100.83,
            successRate: 100
        }
    ];

    const chart = $("benchmark-chart");
    const body = $("benchmark-body");

    chart.replaceChildren();
    body.replaceChildren();

    const maxThroughput = Math.max(
        ...results.map(result => result.throughput)
    );

    for (const result of results) {
        const row = document.createElement("tr");

        addCell(row, result.workers);
        addCell(row, numberFormat.format(result.total));
        addCell(row, result.duration.toFixed(3));
        addCell(row, result.throughput.toFixed(2));
        addCell(row, `${result.successRate.toFixed(2)}%`);

        body.appendChild(row);

        const chartRow = document.createElement("div");
        chartRow.className = "chart-row";

        const label = document.createElement("span");
        label.textContent = `${result.workers} threads`;

        const track = document.createElement("div");
        track.className = "chart-track";

        const bar = document.createElement("div");
        bar.className = "chart-bar";

        bar.style.width =
            `${result.throughput / maxThroughput * 100}%`;

        track.appendChild(bar);

        const value = document.createElement("span");
        value.className = "chart-value";

        value.textContent =
            `${result.throughput.toFixed(2)} tx/s`;

        chartRow.append(label, track, value);
        chart.appendChild(chartRow);
    }
}

// ================================
// REFRESH AND INITIALIZATION
// ================================

async function refreshData() {
    $("refresh-btn").disabled = true;

    try {
        await Promise.all([
            checkHealth(),
            loadDashboard(),
            loadAccounts(),
            loadTransactions()
        ]);

    } finally {
        $("refresh-btn").disabled = false;
    }
}

function initialize() {
    $("refresh-btn").addEventListener(
        "click", refreshData
    );

    $("transaction-type").addEventListener(
        "change", updateTransactionForm
    );

    $("transaction-form").addEventListener(
        "submit", submitTransaction
    );

    $("reset-transaction").addEventListener(
        "click", resetTransaction
    );

    $("simulation-form").addEventListener(
        "submit", startSimulation
    );

    updateTransactionForm();
    loadBenchmark();
    refreshData();
    setSimulationBusy(true);
    pollSimulation();
}

document.addEventListener("DOMContentLoaded", initialize);