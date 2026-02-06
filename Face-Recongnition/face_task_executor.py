import argparse
import os
import sys
import pickle
import numpy as np
import cv2
import matplotlib
matplotlib.use('Agg')  # Use non-interactive backend before importing pyplot
import matplotlib.pyplot as plt
from sklearn.svm import SVC
from sklearn.decomposition import PCA
from sklearn.preprocessing import StandardScaler
# Import functions from existing script
# We append the current directory to sys.path to ensure we can import the local module
sys.path.append(os.path.dirname(os.path.abspath(__file__)))
import face_recognition_pca as fr

def preprocess(args):
    print("Starting Preprocessing...")
    target_size = (100, 100)
    model_type = args.model_type if args.model_type else 'shrink'
    
    print(f"Loading data from {args.data_dir} with type {model_type}")
    X_train, y_train = fr.load_training_data(args.data_dir, target_size, model_type)
    
    if len(X_train) == 0:
        print("No training data found!")
        sys.exit(1)
        
    os.makedirs(args.output_dir, exist_ok=True)
    np.save(os.path.join(args.output_dir, 'X_train.npy'), X_train)
    np.save(os.path.join(args.output_dir, 'y_train.npy'), y_train)
    print(f"Preprocessing done. Data saved to {args.output_dir}")

def train(args):
    print("Starting Training...")
    X_train_path = os.path.join(args.output_dir, 'X_train.npy')
    y_train_path = os.path.join(args.output_dir, 'y_train.npy')
    
    if not os.path.exists(X_train_path) or not os.path.exists(y_train_path):
        print(f"Preprocessed data not found in {args.output_dir}!")
        sys.exit(1)
        
    X_train = np.load(X_train_path)
    y_train = np.load(y_train_path)
    
    print(f"Training model with {len(X_train)} samples...")
    # Use train_model_v2 which returns (pca, svm, scaler)
    pca, svm, scaler = fr.train_model_v2(X_train, y_train)
    
    with open(os.path.join(args.output_dir, 'pca_model.pkl'), 'wb') as f:
        pickle.dump(pca, f)
    with open(os.path.join(args.output_dir, 'svm_model.pkl'), 'wb') as f:
        pickle.dump(svm, f)
    with open(os.path.join(args.output_dir, 'scaler.pkl'), 'wb') as f:
        pickle.dump(scaler, f)
    print("Training done. Model saved.")

def verify(args):
    print("Starting Verification...")
    pca_path = os.path.join(args.output_dir, 'pca_model.pkl')
    svm_path = os.path.join(args.output_dir, 'svm_model.pkl')
    scaler_path = os.path.join(args.output_dir, 'scaler.pkl')
    
    if not os.path.exists(pca_path) or not os.path.exists(svm_path):
        print(f"Model not found in {args.output_dir}!")
        sys.exit(1)
        
    with open(pca_path, 'rb') as f:
        pca = pickle.load(f)
    with open(svm_path, 'rb') as f:
        svm = pickle.load(f)
    
    # Load scaler if exists (v2 model), otherwise create a dummy one for backward compatibility
    if os.path.exists(scaler_path):
        with open(scaler_path, 'rb') as f:
            scaler = pickle.load(f)
    else:
        print("Warning: scaler not found, creating dummy scaler")
        scaler = StandardScaler()
        # We need to fit the scaler with training data shape, but since we don't have it,
        # we'll create a passthrough scaler
        scaler.mean_ = None
        scaler.scale_ = None
    
    target_size = (100, 100)
    print(f"Loading test data from {args.test_dir}")
    X_test, y_test, test_types = fr.load_test_data(args.test_dir, target_size)
    
    if len(X_test) == 0:
        print("No test data found!")
        sys.exit(1)
        
    # Change CWD to output_dir so plots are saved there
    original_cwd = os.getcwd()
    os.chdir(args.output_dir)
    try:
        model_type = args.model_type if args.model_type else 'shrink'
        # Use evaluate_model_v2 which requires scaler parameter
        acc = fr.evaluate_model_v2(pca, svm, scaler, X_test, y_test, test_types, model_type, target_size)
        print(f"Verification done. Accuracy: {acc}")
    finally:
        os.chdir(original_cwd)

def main():
    parser = argparse.ArgumentParser(description='Face Recognition Task Executor')
    parser.add_argument('--stage', required=True, choices=['preprocess', 'train', 'verify'])
    parser.add_argument('--data-dir', default='data')
    parser.add_argument('--test-dir', default='test')
    parser.add_argument('--output-dir', required=True)
    parser.add_argument('--model-type', default='shrink')
    
    args = parser.parse_args()
    
    if args.stage == 'preprocess':
        preprocess(args)
    elif args.stage == 'train':
        train(args)
    elif args.stage == 'verify':
        verify(args)

if __name__ == "__main__":
    main()
