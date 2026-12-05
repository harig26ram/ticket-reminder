#!/usr/bin/env python3
import os
import sys
import subprocess
import tempfile

def decrypt_artifact(enc_file, key_bin, key_pem, output_dir):
    """Decrypt an artifact encrypted by the testers workflow."""
    
    if not os.path.exists(enc_file):
        print(f"Encrypted file not found: {enc_file}")
        return False
    if not os.path.exists(key_bin):
        print(f"Key file not found: {key_bin}")
        return False
    if not os.path.exists(key_pem):
        print(f"PEM file not found: {key_pem}")
        return False
    
    os.makedirs(output_dir, exist_ok=True)
    
    openssl_path = r"C:\Program Files\Git\usr\bin\openssl.exe"
    
    # Decrypt the key using the PEM - the output is a hex string (64 chars)
    with tempfile.NamedTemporaryFile(delete=False, mode='w+b') as key_decrypted:
        key_decrypted_path = key_decrypted.name
    
    try:
        result = subprocess.run([
            openssl_path, 'pkeyutl', '-decrypt',
            '-inkey', key_pem,
            '-pkeyopt', 'rsa_padding_mode:oaep',
            '-in', key_bin,
            '-out', key_decrypted_path
        ], capture_output=True, text=True)
        
        if result.returncode != 0:
            print(f"Failed to decrypt key: {result.stderr}")
            return False
        
        # Read the decrypted key (it's a hex string, e.g., 64 chars)
        with open(key_decrypted_path, 'r') as f:
            aes_key_hex = f.read().strip()
        
        print(f"Decrypted key (hex): {aes_key_hex[:16]}... (len={len(aes_key_hex)})")
        
        # Decrypt the .enc file using AES-256-CBC with the hex key as passphrase
        tar_gz_path = enc_file.replace('.enc', '.tar.gz')
        
        result = subprocess.run([
            openssl_path, 'enc', '-d', '-aes-256-cbc', '-pbkdf2',
            '-in', enc_file,
            '-pass', f'pass:{aes_key_hex}',
            '-out', tar_gz_path
        ], capture_output=True, text=True)
        
        if result.returncode != 0:
            print(f"Failed to decrypt artifact: {result.stderr}")
            return False
        
        # Extract the tar.gz
        result = subprocess.run([
            'tar', 'xzf', tar_gz_path, '-C', output_dir
        ], capture_output=True, text=True)
        
        if result.returncode != 0:
            print(f"Failed to extract tar.gz: {result.stderr}")
            return False
        
        print(f"Successfully decrypted to {output_dir}")
        return True
        
    finally:
        if os.path.exists(key_decrypted_path):
            os.unlink(key_decrypted_path)

if __name__ == '__main__':
    if len(sys.argv) < 4:
        print("Usage: python decrypt3.py <enc_file> <key_bin> <key_pem> [output_dir]")
        sys.exit(1)
    
    enc_file = sys.argv[1]
    key_bin = sys.argv[2]
    key_pem = sys.argv[3]
    output_dir = sys.argv[4] if len(sys.argv) > 4 else 'decrypted'
    
    decrypt_artifact(enc_file, key_bin, key_pem, output_dir)