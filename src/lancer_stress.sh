#!/bin/bash
# Ce script lance 5 instances de Stress1 avec le paramètre 1000 en mode (0 ou 1)
for i in {1..5}; do
    java Stress1 1000 1 &  # Remplacez 0 par 1 pour le mode "Close"
done
wait
