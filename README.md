# Knowledge Atlas

Knowledge Atlas is a sophisticated personal knowledge management application for the Android platform. It is designed to facilitate the visualization, organization, and tracking of complex learning paths through hierarchical data structures and interactive graphical representations. By moving beyond traditional linear list-based tracking, the application provides users with a spatial understanding of their knowledge base.

---

## Core Functionalities

### Interactive Knowledge Map
The primary feature of the application is a custom-engineered, physics-based Knowledge Map. This interactive view allows users to visualize topics as interconnected nodes. 
- Physics Engine: Employs a repulsion and spring-mass system to automatically distribute nodes, ensuring clarity and preventing visual clutter.
- Circular Distribution: Top-level subjects (root nodes) are automatically positioned in a balanced circular arrangement around the center of the viewport to prevent overlap.
- Gesture Support: Includes integrated support for pinch-to-zoom and smooth panning, enabling efficient navigation of extensive data sets.
- Node Manipulation: Non-root nodes can be dynamically repositioned via touch interaction to adjust the visual flow of the map.

### Advanced Topic Management
The application provides a comprehensive suite of tools for managing learning content.
- Hierarchical Structures: Supports the creation of topics with recursive parent-child relationships, allowing for infinite depth in subject categorization.
- Content Richness: Each topic can contain an overview description, detailed study notes, and an array of external web resources.
- Local Resource Storage: Users can attach PDF documents and images directly from their device. These files are securely copied to the application's internal storage directory for persistent, offline access.
- Integrated Viewing: A specialized FileProvider implementation allows for the secure launching of attached documents in system-level viewers.

### 3D Analytics Dashboard
A secondary interaction layer provides a high-fidelity dashboard for progress review.
- Flipper Interface: Utilizes a ViewPager2 implementation with custom PageTransformers to create a 3D card-flipping effect.
- Real-time Statistics: Each card presents live data, including completion status and a circular progress indicator synchronized with the topic's mastery level.

### Progress Tracking and Analytics
- Global Mastery Calculation: The system aggregates progress data from all topics to calculate a global "Knowledge Mastered" percentage, providing a quantitative metric of the user's total learning growth.
- Manual Progress Control: Users can manually calibrate the progress of individual topics using a precision slider (0-100%), with automatic completion flagging at the 100% threshold.

### Dynamic Theme Engine
Knowledge Atlas features a robust theme management system that allows for global aesthetic changes without affecting data integrity.
- Multiple Presets: Includes five distinct color palettes (Neon, Ocean, Forest, Sunset, and Royal).
- System Integration: Full support for Day/Night modes with palettes optimized to reduce ocular strain in low-light environments.
- Persistence: User theme preferences are stored via SharedPreferences and applied during the application's initialization phase.

---

## Technical Architecture

- Language: Java (Android SDK)
- Database: Room Persistence Library (SQLite abstraction) for local, high-performance data storage.
- Backend: Firebase Authentication for secure user credential management and data isolation.
- UI Components: Built with Material Design 3 (M3) standards to ensure a modern and responsive user interface.
- Threading: Custom AppExecutors implementation managing background disk I/O and UI-thread communication to ensure smooth performance.

---

## Security and Data Privacy

- User Isolation: All database queries are filtered using a unique User ID (UID) provided by Firebase, ensuring that personal atlases remain private and inaccessible to other users on the same device.
- Local Storage: Attached documents are stored within the application's private sandbox, protected from external access by other applications.
- Secret Management: Sensitive configuration files, such as the Firebase configuration, are excluded from version control via .gitignore.

---

## Installation and Configuration

1. Clone the repository to your local development environment.
2. Obtain a google-services.json file from your Firebase console and place it in the app directory of the project.
3. Open the project in Android Studio and perform a Gradle Synchronization.
4. Build and deploy the project to an Android device running SDK 24 or higher.

---

## Contribution Guidelines

Development follows standard git workflow practices. Please ensure that any proposed modifications are thoroughly tested for regressions in the Knowledge Map's physics engine and database migration paths.

---

## License

The source code for this project is licensed under the [MIT License](LICENSE). Custom branding and logo assets are excluded.

