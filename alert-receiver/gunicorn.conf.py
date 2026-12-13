import os

bind = f"0.0.0.0:{int(os.environ.get('PORT', '8080'))}"
workers = 1
threads = 4
worker_class = "gthread"
preload_app = False
timeout = 30
graceful_timeout = 15
accesslog = None
errorlog = "-"


def worker_exit(server, worker):
    app = getattr(worker, "wsgi", None)
    if app is not None:
        app.close()
