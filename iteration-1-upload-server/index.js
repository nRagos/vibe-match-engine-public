const express = require("express");
const multer = require("multer");
const cors = require("cors");
const path = require("path");

const app = express();
const PORT = 3001;

// allows the React frontend to call this server
app.use(cors({ origin: "http://localhost:5173" }));

// saves uploaded files to the content folder with their original names
const storage = multer.diskStorage({
    destination: function (req, file, cb) {
        cb(null, path.join(__dirname, "../iteration-1-content-upload"));
    },
    filename: function (req, file, cb) {
        cb(null, file.originalname);
    }
});

const upload = multer({ storage });

// this is the endpoint FileUpload.jsx posts to
app.post("/api/v1/content/upload", upload.single("file"), (req, res) => {
    if (!req.file) {
        return res.status(400).json({ error: "No file received" });
    }
    console.log("Saved:", req.file.originalname);
    res.json({ message: "Upload successful", filename: req.file.originalname });
});

app.listen(PORT, () => {
    console.log(`Upload server running on http://localhost:${PORT}`);
});