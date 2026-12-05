#!/usr/bin/env python3
import os
import sys
import subprocess
import tempfile
import zipfile

def decrypt_artifact(zip_path, key_path, output_dir):
    """Decrypt an artifact encrypted by the testers workflow."""
    # First, unzip the outer zip
    with tempfile.TemporaryDirectory() as tmpdir:
        # Extract the zip
        with zipfile.ZipFile(zip_path, 'r') as zf:
            zf.extractall(tmpdir)
        
        # Find the .enc file (encrypted tar.gz)
        enc_files = []
        for root, dirs, files in os.walk(tmpdir):
            for f in files:
                if f.endswith('.enc'):
                    enc_files.append(os.path.join(root, f))
        
        if not enc_files:
            print("No .enc files found")
            return False
        
        os.makedirs(output_dir, exist_ok=True)
        
        for enc_file in enc_files:
            # Get the key.bin path (same directory as .enc file)
            enc_dir = os.path.dirname(enc_file)
            key_bin = os.path.join(enc_dir, os.path.basename(enc_file).replace('.enc', '.key.bin'))
            
            if not os.path.exists(key_bin):
                print(f"Key file not found: {key_bin}")
                continue
            
            # Decrypt the key using the PEM
            # openssl pkeyutl -decrypt -inkey key.pem -pkeyopt rsa_padding_mode:oaep -in key.bin -out key_decrypted
            with tempfile.NamedTemporaryFile(delete=False) as key_decrypted:
                key_decrypted_path = key_decrypted.name
            
            try:
                result = subprocess.run([
                    'openssl', 'pkeyutl', '-decrypt',
                    '-inkey', key_path,
                    '-pkeyopt', 'rsa_padding_mode:oaep',
                    '-in', key_bin,
                    '-out', key_decrypted_path
                ], capture_output=True, text=True)
                
                if result.returncode != 0:
                    print(f"Failed to decrypt key: {result.stderr}")
                    continue
                
                # Read the decrypted AES key
                with open(key_decrypted_path, 'rb') as f:
                    aes_key = f.read()
                
                # Decrypt the .enc file using AES-256-CBC
                # openssl enc -d -aes-256-cbc -pbkdf2 -in file.enc -pass pass:<key> -out file.tar.gz
                tar_gz_path = enc_file.replace('.enc', '.tar.gz')
                # Need to pass the key as hex
                aes_key_hex = aes_key.hex()
                
                result = subprocess.run([
                    'openssl', 'enc', '-d', '-aes-256-cbc', '-pbkdf2',
                    '-in', enc_file,
                    '-pass', f'pass:{aes_key_hex}',
                    '-out', tar_gz_path
                ], capture_output=True, text=True)
                
                if result.returncode != 0:
                    print(f"Failed to decrypt artifact: {result.stderr}")
                    continue
                
                # Extract the tar.gz
                result = subprocess.run([
                    'tar', 'xzf', tar_gz_path, '-C', output_dir
                ], capture_output=True, text=True)
                
                if result.returncode != 0:
                    print(f"Failed to extract tar.gz: {result.stderr}")
                    continue
                
                print(f"Successfully decrypted to {output_dir}")
                return True
                
            finally:
                if os.path.exists(key_decrypted_path):
                    os.unlink(key_decrypted_path)

if __name__ == '__main__':
    if len(sys.argv) < 3:
        print("Usage: python decrypt.py <zip_file> <key.pem> [output_dir]")
        sys.exit(1)
    
    zip_path = sys.argv[1]
    key_path = sys.argv[2]
    output_dir = sys.argv[3] if len(sys.argv) > 3 else 'decrypted'
    
    decrypt_artifact(zip_path, key_path, output_dir)