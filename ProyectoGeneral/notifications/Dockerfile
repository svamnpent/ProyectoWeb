FROM python:3.13-slim
WORKDIR /app
RUN useradd --system --no-create-home notify && mkdir -p /var/log/phantom && chown notify:notify /var/log/phantom
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY worker.py .
USER notify
ENV NOTIFICATIONS_LOG_FILE=/var/log/phantom/notifications.log
CMD ["python", "-B", "-u", "worker.py"]
