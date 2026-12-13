FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY receiver.py gunicorn.conf.py ./
ENV PYTHONUNBUFFERED=1
CMD ["gunicorn", "--config", "gunicorn.conf.py", "receiver:create_app()"]
