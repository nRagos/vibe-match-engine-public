from fastapi import FastAPI
from app.routers.content import router as content_router
from app.routers.transcript import router as transcript_router

app = FastAPI(
    title="Vibe Match Separation Service",
    description="Separates uploaded media into visual frames, audio, and transcript streams.",
    version="1.0.0"
)

app.include_router(content_router)
app.include_router(transcript_router)

@app.get("/")
def health_check():
    return {"status": "ok", "service": "Vibe Match Separation Service"}