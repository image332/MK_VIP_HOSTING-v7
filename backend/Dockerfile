FROM node:20-bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends python3 python3-venv python3-pip unzip ca-certificates && rm -rf /var/lib/apt/lists/*
WORKDIR /srv
COPY server.js .
ENV PORT=8080 DATA_DIR=/data
VOLUME /data
EXPOSE 8080
CMD ["node","server.js"]
