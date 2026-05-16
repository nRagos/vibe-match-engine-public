from fastapi import FastAPI

app = FastAPI(
    title="Vibe Match Separation Service",
    description="Separates uploaded media into visual frames, audio, and transcript streams.",
    version="1.0.0"
)

@app.get("/")
def health_check():
    return {"status": "ok", "service": "Vibe Match Separation Service"}