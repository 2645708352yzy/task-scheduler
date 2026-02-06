import os
import cv2
import numpy as np
import time
import matplotlib.pyplot as plt
from sklearn.decomposition import PCA
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import accuracy_score
from sklearn.svm import SVC
from sklearn.model_selection import cross_val_score

# 设置随机种子以保证结果可复现
np.random.seed(42)

# 定义路径
TRAIN_DATA_PATH = 'data'
TEST_DATA_PATH = 'test'

# 定义模型类型
MODEL_TYPE_NORMAL = 'normal'
MODEL_TYPE_SHRINK = 'shrink'
MODEL_TYPE_MASK = 'mask'


def handle_low_resolution(img, target_size=(100, 100)):
    """处理低分辨率图像 - 使用Lanczos插值"""
    return cv2.resize(img, target_size, interpolation=cv2.INTER_LANCZOS4)


def handle_masked_face(img, target_size=(100, 100)):
    """处理戴口罩的人脸 - 关注眼睛区域"""
    height = img.shape[0]
    # 只取上半部分60%（眼睛和额头区域）
    upper_face = img[:int(height * 0.6), :]
    return cv2.resize(upper_face, target_size, interpolation=cv2.INTER_LANCZOS4)


def load_training_data(data_path, target_size=(100, 100), model_type=MODEL_TYPE_NORMAL):
    """加载训练数据"""
    X = []
    y = []

    for person_name in sorted(os.listdir(data_path)):  # 排序保证可复现
        person_dir = os.path.join(data_path, person_name)
        if os.path.isdir(person_dir):
            for img_name in sorted(os.listdir(person_dir)):
                img_path = os.path.join(person_dir, img_name)
                
                img = cv2.imread(img_path)
                if img is None:
                    continue
                if len(img.shape) == 3:
                    img = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
                
                # 根据模型类型处理
                if model_type == MODEL_TYPE_SHRINK:
                    img = handle_low_resolution(img, target_size)
                elif model_type == MODEL_TYPE_MASK:
                    height = img.shape[0]
                    upper_face = img[:int(height * 0.6), :]
                    img = cv2.resize(upper_face, target_size)
                else:
                    img = cv2.resize(img, target_size)
                
                # 直方图均衡化
                img = cv2.equalizeHist(img.astype(np.uint8))
                # 归一化
                img = img.astype(np.float32) / 255.0
                
                X.append(img.flatten())
                y.append(person_name)

    return np.array(X), np.array(y)


def load_test_data(test_path, target_size=(100, 100)):
    """加载测试数据"""
    X = []
    y = []
    types = []

    for person_name in sorted(os.listdir(test_path)):
        person_dir = os.path.join(test_path, person_name)
        if os.path.isdir(person_dir):
            for img_name in sorted(os.listdir(person_dir)):
                img_path = os.path.join(person_dir, img_name)
                img_type = 'normal'

                if 'shrink' in img_name.lower():
                    img_type = 'shrink'
                elif 'mask' in img_name.lower():
                    img_type = 'mask'

                img = cv2.imread(img_path)
                if img is None:
                    continue

                if img_type == 'shrink':
                    if len(img.shape) == 3:
                        img = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
                    img = handle_low_resolution(img, target_size)
                elif img_type == 'mask':
                    if len(img.shape) == 3:
                        img = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
                    img = handle_masked_face(img, target_size)
                else:
                    img = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY) if len(img.shape) == 3 else img
                    img = cv2.resize(img, target_size)

                img = cv2.equalizeHist(img.astype(np.uint8))
                img = img.astype(np.float32) / 255.0

                X.append(img.flatten())
                y.append(person_name)
                types.append(img_type)

    return np.array(X), np.array(y), np.array(types)


def train_model_v2(X_train, y_train, n_components=None):
    """优化版模型训练 - 更适合小数据集"""
    if n_components is None:
        # 对于小数据集，使用更多主成分
        n_components = min(len(X_train) - 1, X_train.shape[1] // 10)
    
    print(f"PCA主成分数量: {n_components}")
    
    # 数据标准化
    scaler = StandardScaler()
    X_train_scaled = scaler.fit_transform(X_train)
    
    # PCA降维 - 使用full模式确保稳定性
    pca = PCA(n_components=n_components, whiten=False)
    X_train_pca = pca.fit_transform(X_train_scaled)
    
    # 针对小数据集优化SVM参数
    # 使用较小的C值避免过拟合
    best_score = 0
    best_svm = None
    
    print("优化SVM参数...")
    # 手动网格搜索，避免交叉验证的随机性
    for C in [0.01, 0.1, 1, 10]:
        for gamma in ['scale', 'auto', 0.001, 0.01]:
            svm = SVC(C=C, gamma=gamma, kernel='rbf', probability=True)
            # 使用留一法交叉验证（适合小数据集）
            if len(X_train) <= 20:
                # 对于非常小的数据集，使用3折交叉验证
                scores = cross_val_score(svm, X_train_pca, y_train, cv=3)
            else:
                scores = cross_val_score(svm, X_train_pca, y_train, cv=5)
            score = scores.mean()
            if score > best_score:
                best_score = score
                best_svm = svm
    
    best_svm.fit(X_train_pca, y_train)
    print(f"最佳交叉验证得分: {best_score:.4f}")
    
    return pca, best_svm, scaler


def evaluate_model_v2(pca, svm, scaler, X_test, y_test, test_types, model_type, target_size):
    """优化版模型评估"""
    # 数据标准化
    X_test_scaled = scaler.transform(X_test)
    
    # PCA投影
    X_test_pca = pca.transform(X_test_scaled)
    
    # 预测
    y_pred = svm.predict(X_test_pca)
    
    # 计算准确率
    accuracy = accuracy_score(y_test, y_pred)
    print(f"\n【{model_type}】总体准确率: {accuracy:.4f}")
    
    for img_type in np.unique(test_types):
        mask = test_types == img_type
        if np.sum(mask) > 0:
            type_accuracy = accuracy_score(y_test[mask], y_pred[mask])
            print(f"  {img_type}类型准确率: {type_accuracy:.4f}")
    
    # 可视化预测结果
    plt.figure(figsize=(12, 8))
    for i, (true_label, pred_label, img_type) in enumerate(zip(y_test, y_pred, test_types)):
        plt.subplot(2, 4, i + 1)
        img = X_test[i].reshape(target_size)
        plt.imshow(img, cmap='gray')
        color = 'green' if true_label == pred_label else 'red'
        title = f'True: {true_label}\nPred: {pred_label}\nType: {img_type}'
        plt.title(title, color=color, fontsize=10)
        plt.axis('off')
    plt.tight_layout()
    plt.savefig(f'prediction_results_{model_type}_v2.png')
    plt.show()
    
    # 可视化特征脸
    if hasattr(pca, 'components_'):
        n_show = min(pca.n_components_, 20)
        eigenfaces = pca.components_[:n_show].reshape((n_show, target_size[0], target_size[1]))
        
        plt.figure(figsize=(12, 8))
        for i in range(n_show):
            plt.subplot(4, 5, i + 1)
            plt.imshow(eigenfaces[i], cmap='gray')
            plt.title(f'PC{i+1}')
            plt.axis('off')
        plt.tight_layout()
        plt.savefig(f'eigenfaces_{model_type}_v2.png')
        plt.show()
    
    return accuracy


def train_ensemble_model(X_train, y_train, target_size=(100, 100)):
    """集成模型 - 结合完整人脸和眼睛区域特征"""
    # 1. 完整人脸模型
    print("\n训练完整人脸模型...")
    n_comp_full = min(len(X_train) - 1, 15)
    pca_full, svm_full, scaler_full = train_model_v2(X_train, y_train, n_components=n_comp_full)
    
    # 2. 眼睛区域模型
    print("\n训练眼睛区域模型...")
    X_train_eyes = []
    for img in X_train:
        img_2d = img.reshape(target_size)
        upper = img_2d[:int(target_size[0] * 0.6), :]
        upper_resized = cv2.resize(upper, target_size)
        X_train_eyes.append(upper_resized.flatten())
    X_train_eyes = np.array(X_train_eyes)
    
    n_comp_eyes = min(len(X_train_eyes) - 1, 15)
    pca_eyes, svm_eyes, scaler_eyes = train_model_v2(X_train_eyes, y_train, n_components=n_comp_eyes)
    
    return (pca_full, svm_full, scaler_full), (pca_eyes, svm_eyes, scaler_eyes)


def predict_ensemble(models_full, models_eyes, X_test, test_types, target_size=(100, 100)):
    """集成预测 - 根据图像类型选择模型"""
    pca_full, svm_full, scaler_full = models_full
    pca_eyes, svm_eyes, scaler_eyes = models_eyes
    
    y_pred = []
    
    for i, (img, img_type) in enumerate(zip(X_test, test_types)):
        if img_type == 'mask':
            # 戴口罩图像使用眼睛区域模型
            img_2d = img.reshape(target_size)
            upper = img_2d[:int(target_size[0] * 0.6), :]
            upper_resized = cv2.resize(upper, target_size).flatten().reshape(1, -1)
            
            img_scaled = scaler_eyes.transform(upper_resized)
            img_pca = pca_eyes.transform(img_scaled)
            pred = svm_eyes.predict(img_pca)[0]
        else:
            # 其他图像使用完整模型
            img_scaled = scaler_full.transform(img.reshape(1, -1))
            img_pca = pca_full.transform(img_scaled)
            pred = svm_full.predict(img_pca)[0]
        
        y_pred.append(pred)
    
    return np.array(y_pred)


def main():
    target_size = (100, 100)
    
    print("=" * 60)
    print("优化版人脸识别系统 v2.0")
    print("=" * 60)
    
    # 加载数据
    print("\n加载测试数据...")
    X_test, y_test, test_types = load_test_data(TEST_DATA_PATH, target_size)
    print(f"测试样本: {len(X_test)}个")
    
    print("\n加载训练数据...")
    X_train, y_train = load_training_data(TRAIN_DATA_PATH, target_size, MODEL_TYPE_NORMAL)
    print(f"训练样本: {len(X_train)}个")
    
    if len(X_test) == 0 or len(X_train) == 0:
        print("数据加载失败！")
        return
    
    # 方案1: 单一优化模型
    print("\n" + "=" * 60)
    print("方案1: 单一优化模型")
    print("=" * 60)
    pca, svm, scaler = train_model_v2(X_train, y_train)
    acc1 = evaluate_model_v2(pca, svm, scaler, X_test, y_test, test_types, "optimized", target_size)
    
    # 方案2: 集成模型（针对不同图像类型使用不同策略）
    print("\n" + "=" * 60)
    print("方案2: 集成模型（针对Mask图像优化）")
    print("=" * 60)
    models_full, models_eyes = train_ensemble_model(X_train, y_train, target_size)
    y_pred_ensemble = predict_ensemble(models_full, models_eyes, X_test, test_types, target_size)
    
    acc2 = accuracy_score(y_test, y_pred_ensemble)
    print(f"\n【集成模型】总体准确率: {acc2:.4f}")
    for img_type in np.unique(test_types):
        mask = test_types == img_type
        if np.sum(mask) > 0:
            type_acc = accuracy_score(y_test[mask], y_pred_ensemble[mask])
            print(f"  {img_type}类型准确率: {type_acc:.4f}")
    
    # 可视化集成模型结果
    plt.figure(figsize=(12, 8))
    for i, (true, pred, img_type) in enumerate(zip(y_test, y_pred_ensemble, test_types)):
        plt.subplot(2, 4, i + 1)
        img = X_test[i].reshape(target_size)
        plt.imshow(img, cmap='gray')
        color = 'green' if true == pred else 'red'
        title = f'True: {true}\nPred: {pred}\nType: {img_type}'
        plt.title(title, color=color, fontsize=10)
        plt.axis('off')
    plt.tight_layout()
    plt.savefig('prediction_results_ensemble_v2.png')
    plt.show()
    
    print("\n" + "=" * 60)
    print("优化总结:")
    print(f"  方案1准确率: {acc1:.4f}")
    print(f"  方案2准确率: {acc2:.4f}")
    print("=" * 60)


if __name__ == "__main__":
    start = time.perf_counter()
    main()
    end = time.perf_counter()
    print(f'\n总运行时间: {end-start:.3f}s')
