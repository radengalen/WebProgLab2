const form = document.getElementById("point-form");
const xInput = document.getElementById("x-input");
const errorMessage = document.getElementById("error-message");
const requestInfo = document.getElementById("request-info");
const resultsBody = document.getElementById("results-body");
const graphNote = document.getElementById("graph-note");
const canvas = document.getElementById("graph");
const ctx = canvas.getContext("2d");
const submitButton = form.querySelector('button[type="submit"]');
const NUMBER_PATTERN = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/;
let results = [];

function selectedRadii() {
    return Array.from(form.querySelectorAll('input[name="r"]:checked'), input => Number(input.value));
}

// AJAX: the server, not JavaScript, calculates hit/miss and stores history.
form.addEventListener("submit", async event => {
    event.preventDefault();
    errorMessage.textContent = "";
    const x = xInput.value.trim().replace(",", ".");
    const y = form.querySelector('input[name="y"]:checked');
    const radii = selectedRadii();

    if (!NUMBER_PATTERN.test(x) || !Number.isFinite(Number(x)) || Number(x) <= -5 || Number(x) >= 5) {
        errorMessage.textContent = "X must be a number strictly between -5 and 5.";
        return;
    }
    if (!y || !/^(?:-[1-4]|[0-4])$/.test(y.value)) {
        errorMessage.textContent = "Select a Y value from -4 to 4.";
        return;
    }
    if (!radii.length || radii.some(r => ![1, 2, 3, 4, 5].includes(r))) {
        errorMessage.textContent = "Select at least one R value from 1 to 5.";
        return;
    }

    const body = new URLSearchParams();
    body.set("x", x);
    body.set("y", y.value);
    radii.forEach(r => body.append("r", String(r)));
    submitButton.disabled = true;
    try {
        await requestResults({ method: "POST", body });
    } catch (error) {
        errorMessage.textContent = error.message;
    } finally {
        submitButton.disabled = false;
    }
});

async function requestResults(options) {
    const response = await fetch(form.action, { ...options, cache: "no-store" });
    let data;
    try { data = await response.json(); }
    catch { throw new Error(`Server returned an invalid response (HTTP ${response.status}).`); }
    if (!response.ok) throw new Error(data.error || `HTTP ${response.status}`);
    results = data.results;
    renderResults();
    drawGraph();
    requestInfo.textContent = `Server time: ${formatDate(data.serverTime)} | Request processing: ${data.executionMs.toFixed(3)} ms`;
}

function formatDate(value) {
    if (!value) return "—";
    return new Date(value).toLocaleString("ru-RU");
}

function renderResults() {
    resultsBody.replaceChildren();
    results.slice().reverse().forEach(result => {
        const row = document.createElement("tr");
        const values = [result.x, result.y, result.r, result.hit ? "Попадание" : "Промах", formatDate(result.time), result.executionMs.toFixed(3)];
        values.forEach((value, i) => {
            const cell = document.createElement("td");
            cell.textContent = value;
            if (i === 3) cell.className = result.hit ? "hit" : "miss";
            row.appendChild(cell);
        });
        resultsBody.appendChild(row);
    });
}

// Draw the largest selected R; only points evaluated at that R are plotted.
function drawGraph() {
    const radii = selectedRadii();
    const r = radii.length ? Math.max(...radii) : 0;
    const cx = canvas.width / 2;
    const cy = canvas.height / 2;
    const scale = Math.min(canvas.width, canvas.height) * 0.4 / 5;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    graphNote.textContent = r ? `Graph: R = ${r}${radii.length > 1 ? " (largest selected radius)" : ""}` : "Select R to display the area.";
    if (r) {
        ctx.fillStyle = "#3b95e8";
        // Rectangle: first quadrant, width R and height R/2.
        ctx.fillRect(cx, cy - r * scale / 2, r * scale, r * scale / 2);
        // Quarter circle: second quadrant, radius R/2.
        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, r * scale / 2, Math.PI, 1.5 * Math.PI);
        ctx.closePath();
        ctx.fill();
        // Triangle: third quadrant, both legs R.
        ctx.beginPath();
        ctx.moveTo(cx - r * scale, cy);
        ctx.lineTo(cx, cy);
        ctx.lineTo(cx, cy + r * scale);
        ctx.closePath();
        ctx.fill();
    }
    ctx.strokeStyle = ctx.fillStyle = "#111";
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(20, cy); ctx.lineTo(canvas.width - 20, cy);
    ctx.lineTo(canvas.width - 28, cy - 5);
    ctx.moveTo(canvas.width - 20, cy); ctx.lineTo(canvas.width - 28, cy + 5);
    ctx.moveTo(cx, canvas.height - 20); ctx.lineTo(cx, 20);
    ctx.lineTo(cx - 5, 28); ctx.moveTo(cx, 20); ctx.lineTo(cx + 5, 28);
    ctx.stroke();
    ctx.font = "12px sans-serif";
    for (let i = -5; i <= 5; i++) {
        if (i === 0) continue;
        const x = cx + i * scale, y = cy - i * scale;
        ctx.beginPath();
        ctx.moveTo(x, cy - 4); ctx.lineTo(x, cy + 4);
        ctx.moveTo(cx - 4, y); ctx.lineTo(cx + 4, y);
        ctx.stroke();
        ctx.fillText(String(i), x - 8, cy - 8);
        ctx.fillText(String(i), cx + 7, y + 4);
    }
    ctx.fillText("X", canvas.width - 17, cy - 8);
    ctx.fillText("Y", cx + 8, 18);
    results.filter(result => result.r === r).forEach(result => {
        ctx.beginPath();
        ctx.arc(cx + result.x * scale, cy - result.y * scale, 4, 0, 2 * Math.PI);
        ctx.fillStyle = result.hit ? "green" : "#b00020";
        ctx.fill();
        ctx.stroke();
    });
}

form.querySelectorAll('input[name="r"]').forEach(input => input.addEventListener("change", drawGraph));
drawGraph();
submitButton.disabled = true;
requestResults({ method: "GET" })
    .catch(error => { requestInfo.textContent = "History unavailable: " + error.message; })
    .finally(() => { submitButton.disabled = false; });
