FROM ubuntu:latest
LABEL authors="bro11"

ENTRYPOINT ["top", "-b"]