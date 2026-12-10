#!/bin/sh
# Compile le projet Smart Parking (Java 11 ou plus)
rm -rf build && mkdir build
javac -encoding UTF-8 -cp lib/jade.jar -d build src/smartparking/*.java src/smartparking/agents/*.java src/smartparking/model/*.java src/smartparking/llm/*.java src/smartparking/gui/*.java src/smartparking/web/*.java || exit 1
cp -r src/web build/web              # la page 3D (HTML, JavaScript, Three.js)
cp -r src/knowledge build/knowledge  # les documents du RAG (règlement, tarifs, services)
echo "Compilation reussie."
