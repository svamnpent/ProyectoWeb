FROM python:3.13-alpine
WORKDIR /app
RUN addgroup -S payment && adduser -S payment -G payment && \
    mkdir -p /var/log/phantom && chown payment:payment /var/log/phantom
COPY server.py .
USER payment
EXPOSE 8092
ENV PAYMENTS_LOG_FILE=/var/log/phantom/payments.log
CMD ["python", "-B", "-u", "server.py"]
