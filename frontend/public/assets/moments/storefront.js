import '../motion/motion.js';
import highlight from './word-highlight/moment.js';
import * as helpers from './lib.js';

const statement = document.querySelector('[data-moment="word-highlight"]');
if (statement) highlight(statement, {}, helpers);
