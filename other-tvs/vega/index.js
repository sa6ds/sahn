import {AppRegistry, LogBox} from 'react-native';
import {App} from './App';
import {name} from './app.json';

LogBox.ignoreAllLogs();
AppRegistry.registerComponent(name, () => App);
