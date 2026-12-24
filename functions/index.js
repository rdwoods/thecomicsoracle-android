const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getAppCheck } = require("firebase-admin/app-check");
const express = require("express");
const axios = require("axios");

initializeApp();

const comicsVineApiKey = defineSecret("COMICS_VINE_API_KEY");
const app = express();

const verifyAppCheck = async (req, res, next) => {
  const appCheckToken = req.header("X-Firebase-AppCheck");
  if (!appCheckToken) {
    return res.status(401).json({ error: "Unauthorized: Missing App Check token" });
  }

  try {
    await getAppCheck().verifyToken(appCheckToken);
    return next();
  } catch (err) {
    console.warn("App Check verification failed:", err.message);
    return res.status(401).json({ error: "Unauthorized: Invalid App Check token" });
  }
};

app.use(verifyAppCheck);

app.get("*", async (req, res) => {
  try {
    const subpath = req.path.replace(/^\/+/, "");
    const targetUrl = `https://comicvine.gamespot.com/api/${subpath}`;
    const { api_key: _ignoredApiKey, ...safeQuery } = req.query;

    console.log("Proxying request to:", targetUrl);

    const response = await axios.get(targetUrl, {
      params: {
        ...safeQuery,
        api_key: comicsVineApiKey.value(),
        format: "json",
      },
      headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
        "Referer": "https://comicvine.gamespot.com/",
        "Accept": "application/json",
      },
    });

    res.status(response.status).json(response.data);
  } catch (error) {
    console.error("Proxy error:", error.message, error.response?.data);
    res.status(error.response?.status || 500).json({
      error: error.message,
      details: error.response?.data || null,
    });
  }
});

exports.comicvineproxy = onRequest({ secrets: [comicsVineApiKey], invoker: "public" }, app);
