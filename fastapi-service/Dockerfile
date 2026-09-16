FROM python:3.11-slim

# ffmpeg decodes the downloaded audio for Whisper and remuxes it for yt-dlp.
# Without it every transcription fails at the decode step.
RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY requirements.txt ./

# CPU-only torch, installed before everything else. The default PyPI wheel bundles
# the CUDA runtime, which adds roughly 2 GB to the image for a GPU App Service
# does not have. torch is then dropped from requirements so pip cannot replace
# this build with the PyPI one.
#
# triton is removed afterwards: the Linux torch wheel declares it even in CPU
# builds, it is a GPU kernel compiler worth ~900 MB, and nothing here compiles
# GPU kernels. Whisper runs fine without it.
RUN pip install --no-cache-dir --upgrade pip \
    && pip install --no-cache-dir torch==2.12.0 --index-url https://download.pytorch.org/whl/cpu \
    && grep -v "^torch==" requirements.txt > /tmp/requirements-no-torch.txt \
    && pip install --no-cache-dir -r /tmp/requirements-no-torch.txt \
    && pip uninstall -y triton

# Bake the Whisper weights into the image. Otherwise the first request after every
# restart spends ~140 MB and a minute downloading them onto an ephemeral disk.
RUN python -c "import whisper; whisper.load_model('base')"

COPY main.py ./
COPY app ./app

# Torch sizes its thread pool from the HOST's core count, not the container's CPU
# quota. On a 1-vCPU App Service it would start 8 threads that thrash against one
# core: measured, the same 45s Short took 24s with this set to 1 and had not
# finished after 10 minutes without it. Raise this to match the vCPU count if the
# service is ever moved to a larger tier.
ENV OMP_NUM_THREADS=1
ENV MKL_NUM_THREADS=1

# Shorts run well under this; the cap stops a stray full-length link from
# occupying the service for several minutes.
ENV YOUTUBE_MAX_DURATION_SEC=200
ENV PORT=8000

EXPOSE 8000

CMD ["sh", "-c", "uvicorn main:app --host 0.0.0.0 --port ${PORT}"]
